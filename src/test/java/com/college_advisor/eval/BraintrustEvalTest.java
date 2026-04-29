package com.college_advisor.eval;

import com.college_advisor.eval.braintrust.BraintrustEvent;
import com.college_advisor.eval.braintrust.BraintrustLogger;
import com.college_advisor.eval.listener.LlmCallEvent;
import com.college_advisor.eval.listener.LlmEventListener;
import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.RouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.Plan;
import com.college_advisor.service.graph.state.PlanTask;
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
 * Braintrust evaluation harness — observability only, no accuracy scoring.
 *
 * Logs per-case: actual route, node history, plan (if generated),
 * per-LLM-call tool names + tokens + latency.
 *
 * Run: ./mvnw test -Dtest=BraintrustEvalTest
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BraintrustEvalTest {

    private static final String PROJECT_NAME = "college-advisor";
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneOffset.UTC);

    // ── Eval inputs: representative cases from each route ──────────────────────
    private static final List<String> INPUTS = List.of(

            // simple_task — lookup / filter / search
            "What is STAT 432?",
            "What are the prerequisites for STAT 425?",
            "Which STAT courses teach Python?",
            "Who teaches STAT 432?",
            "Which courses list STAT 400 as a prerequisite?",

            // clarify — missing context
            "Help me choose courses",
            "I am a junior in the STAT major. What should I take next?",

            // build_single_plan — single advising goal with sufficient context
            "I am a sophomore in the STAT major and I have completed STAT 100 and STAT 200. Recommend me 3 courses for next semester.",
            "I am a junior in the STAT major and I want to take STAT 400 and STAT 432 next semester. Help me build a schedule that avoids Friday classes.",
            "I am a junior in the STAT major and have completed STAT 100, STAT 200, STAT 400, and STAT 410. Help me plan my remaining semesters to graduate on time.",

            // planner — two or more separable advising goals
            "I am a sophomore in the STAT major and have completed STAT 100 and STAT 107. Recommend me courses for next semester, then build me a schedule around them.",
            "I am a junior in the STAT major and have completed STAT 200, STAT 400, and STAT 410. I still need 2 electives — recommend them and then build me a schedule for next semester."
    );

    // ──────────────────────────────────────────────────────────────────────────

    private static HikariDataSource         dataSource;
    private static CompiledGraph<MainState>  graph;
    private static LlmEventListener         listener;
    private static BraintrustLogger         braintrust;
    private static String                   experimentId;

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

        // Shared listener — injected into both ChatModel and RouterClient
        listener = new LlmEventListener();
        List<ChatModelListener> listenerList = List.of(listener);

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .baseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
                .apiKey(dashApiKey)
                .modelName(modelName)
                .temperature(0.2)
                .listeners(listenerList)
                .build();

        RouterClient routerClient = new RouterClient(dashApiKey, modelName, listenerList);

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

        graph = ParentGraph.build(routerClient, chatModel,
                courseData, sections, graduation, profRating, skill);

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
        for (String input : INPUTS) {
            runSingleCase(input);
        }
    }

    // ──────────────────────────────────────────────────────────────────────────

    private void runSingleCase(String input) throws Exception {
        listener.reset();

        long wallStart = System.currentTimeMillis();
        MainState state;
        try {
            state = graph.invoke(Map.of("userInput", input)).get();
        } catch (Exception e) {
            System.err.printf("[BraintrustEvalTest] graph.invoke failed for [%s]: %s%n", input, e);
            return;
        }
        long wallLatencyMs = System.currentTimeMillis() - wallStart;

        List<LlmCallEvent> calls = listener.snapshot();

        // Per-call detail: model, tokens, latency, tool calls made in that turn
        List<Map<String, Object>> llmCallMaps = new ArrayList<>();
        for (LlmCallEvent call : calls) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("model",            call.modelName());
            m.put("promptTokens",     call.promptTokens());
            m.put("completionTokens", call.completionTokens());
            m.put("totalTokens",      call.totalTokens());
            m.put("latencyMs",        call.latencyMs());
            m.put("toolCalls",        call.toolCalls());
            llmCallMaps.add(m);
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("route",       state.routeDecision());
        metadata.put("nodeHistory", state.nodeHistory());
        metadata.put("plan",        serializePlan(state.plan()));
        metadata.put("llmCalls",    llmCallMaps);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalLatencyMs",   wallLatencyMs);
        metrics.put("promptTokens",     listener.totalPromptTokens());
        metrics.put("completionTokens", listener.totalCompletionTokens());
        metrics.put("totalTokens",      listener.totalTokens());
        metrics.put("llmCallCount",     calls.size());

        BraintrustEvent event = new BraintrustEvent(
                UUID.randomUUID().toString(),
                input,
                state.response() != null ? state.response() : "",
                metadata,
                metrics,
                List.of(state.routeDecision())   // tag = actual route taken
        );

        braintrust.logEvent(experimentId, event);

        System.out.printf("[eval] route=%-20s | latency=%5dms | tokens=%4d (p=%4d c=%3d) | calls=%d%n",
                state.routeDecision(), wallLatencyMs,
                listener.totalTokens(), listener.totalPromptTokens(),
                listener.totalCompletionTokens(), calls.size());
    }

    /**
     * Converts a Plan into a JSON-friendly structure for Braintrust metadata.
     * Returns null if no plan was generated (clarify / simple_task routes).
     */
    private static Object serializePlan(Plan plan) {
        if (plan == null || plan.chains() == null || plan.chains().isEmpty()) {
            return null;
        }
        List<List<Map<String, Object>>> chains = new ArrayList<>();
        for (List<PlanTask> chain : plan.chains()) {
            List<Map<String, Object>> serializedChain = new ArrayList<>();
            for (PlanTask task : chain) {
                Map<String, Object> t = new LinkedHashMap<>();
                t.put("id",          task.id());
                t.put("taskType",    task.taskType());
                t.put("goal",        task.goal());
                t.put("constraints", task.constraints());
                serializedChain.add(t);
            }
            chains.add(serializedChain);
        }
        return chains;
    }
}
