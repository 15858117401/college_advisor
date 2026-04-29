package com.college_advisor.eval;

import com.college_advisor.eval.braintrust.BraintrustEvent;
import com.college_advisor.eval.braintrust.BraintrustLogger;
import com.college_advisor.eval.dataset.EvalCase;
import com.college_advisor.eval.dataset.EvalDataset;
import com.college_advisor.eval.listener.LlmCallEvent;
import com.college_advisor.eval.listener.LlmEventListener;
import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.RouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.rag.client.EmbeddingClient;
import com.college_advisor.service.tools.*;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Braintrust evaluation harness.
 *
 * Runs all EvalDataset.CASES through the full graph pipeline,
 * captures token usage and latency via LlmEventListener,
 * and logs results to a new Braintrust experiment.
 *
 * Run: ./mvnw test -Dtest=BraintrustEvalTest
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BraintrustEvalTest {

    private static final String PROJECT_NAME = "college-advisor";
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneOffset.UTC);

    private static HikariDataSource        dataSource;
    private static CompiledGraph<MainState> graph;
    private static LlmEventListener        listener;
    private static BraintrustLogger        braintrust;
    private static String                  experimentId;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = BraintrustEvalTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }

        String dashApiKey     = props.getProperty("dashscope.api-key");
        String modelName      = props.getProperty("dashscope.model-name");
        String embeddingModel = props.getProperty("dashscope.embedding-model-name");
        String tavilyApiKey   = props.getProperty("tavily.api-key");
        String braintrustKey  = props.getProperty("braintrust.api-key");

        // 1. Shared listener — injected into both ChatModel and RouterClient
        listener = new LlmEventListener();
        List<ChatModelListener> listenerList = List.of(listener);

        // 2. ChatModel with listener
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .baseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
                .apiKey(dashApiKey)
                .modelName(modelName)
                .temperature(0.2)
                .listeners(listenerList)
                .build();

        // 3. RouterClient with listener (uses the new overload)
        RouterClient routerClient = new RouterClient(dashApiKey, modelName, listenerList);

        // 4. DB + tools (same pattern as SimpleTaskLlmTest)
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(props.getProperty("spring.datasource.url"));
        hikari.setUsername(props.getProperty("spring.datasource.username").strip());
        hikari.setPassword(props.getProperty("spring.datasource.password").strip());
        dataSource = new HikariDataSource(hikari);

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        EmbeddingClient embeddingClient = new EmbeddingClient(dashApiKey, embeddingModel, 768);
        TavilyClient tavily = new TavilyClient(tavilyApiKey);

        CourseDataTools    courseData  = new CourseDataTools(jdbc, embeddingClient);
        CourseSectionTools sections    = new CourseSectionTools(jdbc);
        GraduationTools    graduation  = new GraduationTools(jdbc);
        ProfessorRatingTools profRating = new ProfessorRatingTools(tavily);
        SkillTools         skill       = new SkillTools(jdbc);

        // 5. Compile full production graph
        graph = ParentGraph.build(routerClient, chatModel,
                courseData, sections, graduation, profRating, skill);

        // 6. Create Braintrust experiment
        braintrust = new BraintrustLogger(braintrustKey);
        String experimentName = PROJECT_NAME + "-" + FMT.format(Instant.now());
        experimentId = braintrust.createExperiment(PROJECT_NAME, experimentName);
        System.out.println("[BraintrustEvalTest] experiment: " + experimentName + " id=" + experimentId);
    }

    @AfterAll
    static void tearDown() {
        if (dataSource != null) dataSource.close();
    }

    @Test
    @Order(1)
    void runEval() throws Exception {
        for (EvalCase evalCase : EvalDataset.CASES) {
            runSingleCase(evalCase);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────

    private void runSingleCase(EvalCase evalCase) throws Exception {
        listener.reset();

        long wallStart = System.currentTimeMillis();
        MainState state;
        try {
            state = graph.invoke(Map.of("userInput", evalCase.input())).get();
        } catch (Exception e) {
            System.err.printf("[BraintrustEvalTest] graph.invoke failed for [%s]: %s%n",
                    evalCase.input(), e.getMessage());
            return;
        }
        long wallLatencyMs = System.currentTimeMillis() - wallStart;

        List<LlmCallEvent> calls = listener.snapshot();

        // Build per-call detail for metadata
        List<Map<String, Object>> llmCallMaps = new ArrayList<>();
        for (LlmCallEvent call : calls) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("model",            call.modelName());
            m.put("promptTokens",     call.promptTokens());
            m.put("completionTokens", call.completionTokens());
            m.put("totalTokens",      call.totalTokens());
            m.put("latencyMs",        call.latencyMs());
            llmCallMaps.add(m);
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("route",         state.routeDecision());
        metadata.put("nodeHistory",   state.nodeHistory());
        metadata.put("expectedRoute", evalCase.expectedRoute());
        metadata.put("llmCalls",      llmCallMaps);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalLatencyMs",   wallLatencyMs);
        metrics.put("promptTokens",     listener.totalPromptTokens());
        metrics.put("completionTokens", listener.totalCompletionTokens());
        metrics.put("totalTokens",      listener.totalTokens());
        metrics.put("llmCallCount",     calls.size());

        BraintrustEvent event = new BraintrustEvent(
                UUID.randomUUID().toString(),
                evalCase.input(),
                state.response() != null ? state.response() : "",
                metadata,
                metrics,
                List.of(evalCase.expectedRoute())
        );

        braintrust.logEvent(experimentId, event);

        System.out.printf("[eval] route=%-20s | latency=%5dms | tokens=%4d (p=%4d c=%3d) | calls=%d%n",
                state.routeDecision(), wallLatencyMs,
                listener.totalTokens(), listener.totalPromptTokens(),
                listener.totalCompletionTokens(), calls.size());
    }
}
