package com.college_advisor.eval;

import com.college_advisor.eval.braintrust.BraintrustLogger;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * Runs all Braintrust eval inputs concurrently.
 * Each case gets its own LlmEventListener + ChatModel + RouterClient + graph
 * so per-case token counts are perfectly isolated.
 *
 * Thread pool size: 4 (avoids overwhelming DashScope rate limits).
 *
 * Run: ./mvnw test -Dtest=BraintrustEvalConcurrentTest
 */
class BraintrustEvalConcurrentTest {

    private static final int POOL_SIZE = 4;
    private static final String PROJECT_NAME = "college-advisor";
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneOffset.UTC);

    // All inputs from every category — pulled from BraintrustEvalTest
    private static final List<String> ALL_INPUTS = Stream.of(
            BraintrustEvalTest.simpleTaskInputs(),
            BraintrustEvalTest.clarifyInputs(),
            BraintrustEvalTest.buildSinglePlanInputs(),
            BraintrustEvalTest.plannerInputs()
    ).flatMap(s -> s).toList();

    // Shared across tasks (thread-safe / stateless)
    private static String           dashApiKey;
    private static String           modelName;
    private static String           embeddingModel;
    private static String           tavilyApiKey;
    private static HikariDataSource dataSource;
    private static CourseDataTools  courseData;
    private static CourseSectionTools sections;
    private static GraduationTools  graduation;
    private static ProfessorRatingTools profRating;
    private static SkillTools       skill;
    private static BraintrustLogger braintrust;
    private static String           experimentId;
    private static ExecutorService  executor;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = BraintrustEvalConcurrentTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }

        dashApiKey    = props.getProperty("dashscope.api-key");
        modelName     = props.getProperty("dashscope.model-name");
        embeddingModel = props.getProperty("dashscope.embedding-model-name");
        tavilyApiKey  = props.getProperty("tavily.api-key");
        String braintrustKey = props.getProperty("braintrust.api-key");

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(props.getProperty("spring.datasource.url"));
        hikari.setUsername(props.getProperty("spring.datasource.username").strip());
        hikari.setPassword(props.getProperty("spring.datasource.password").strip());
        hikari.setMaximumPoolSize(POOL_SIZE + 2);
        dataSource = new HikariDataSource(hikari);

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        EmbeddingClient embeddingClient = new EmbeddingClient(dashApiKey, embeddingModel, 768);
        TavilyClient tavily = new TavilyClient(tavilyApiKey);

        // Tools are stateless — safe to share across threads
        courseData  = new CourseDataTools(jdbc, embeddingClient);
        sections    = new CourseSectionTools(jdbc);
        graduation  = new GraduationTools(jdbc);
        profRating  = new ProfessorRatingTools(tavily);
        skill       = new SkillTools(jdbc);

        braintrust = new BraintrustLogger(braintrustKey);
        String experimentName = PROJECT_NAME + "-concurrent-" + FMT.format(Instant.now());
        experimentId = braintrust.createExperiment(PROJECT_NAME, experimentName);
        System.out.println("[BraintrustEvalConcurrentTest] experiment: " + experimentName
                + " id=" + experimentId + " cases=" + ALL_INPUTS.size());

        executor = Executors.newFixedThreadPool(POOL_SIZE);
    }

    @AfterAll
    static void tearDown() {
        if (executor != null) executor.shutdown();
        if (dataSource != null) dataSource.close();
    }

    @Test
    void runAll() {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (String input : ALL_INPUTS) {
            futures.add(CompletableFuture.runAsync(() -> {
                try {
                    runIsolated(input);
                } catch (Exception e) {
                    System.err.printf("[BraintrustEvalConcurrentTest] failed [%s]: %s%n", input, e);
                }
            }, executor));
        }
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
    }

    /**
     * Runs one case with its own listener, model, router, and graph.
     * No shared mutable state — safe to call from multiple threads.
     */
    private static void runIsolated(String input) throws Exception {
        LlmEventListener caseListener = new LlmEventListener();
        List<ChatModelListener> ll = List.of(caseListener);

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .baseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
                .apiKey(dashApiKey)
                .modelName(modelName)
                .temperature(0.2)
                .listeners(ll)
                .build();

        CompiledGraph<MainState> caseGraph = ParentGraph.build(
                new RouterClient(dashApiKey, modelName, ll),
                chatModel,
                courseData, sections, graduation, profRating, skill);

        BraintrustEvalTest.runSingleCase(input, caseListener, caseGraph, braintrust, experimentId);
    }
}
