package com.college_advisor.service.Nodes.SimpleTaskNode;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.college_advisor.service.tools.FilterCoursesTool;
import com.college_advisor.service.tools.FindCoursesByInstructorTool;
import com.college_advisor.service.tools.FindCoursesByPrerequisiteTool;
import com.college_advisor.service.tools.GetCourseDetailsTool;
import com.college_advisor.service.tools.GetCourseSectionsTool;
import com.college_advisor.service.tools.GetGraduationRequirementsTool;
import com.college_advisor.service.tools.SearchCoursesTool;
import com.college_advisor.service.tools.SearchRateMyProfessorTool;
import com.college_advisor.service.tools.SearchRedditTool;
import com.college_advisor.service.tools.TavilyClient;
import com.college_advisor.service.tools.ToolRegistry;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 全链路测试：真实 Router → simple_task → ReAct 循环（真实 tools）。
 * 测试用例直接复用 RouterLlmTest.reactAgentInputs()，两者保持同步。
 *
 * 运行：./mvnw test -Dtest=SimpleTaskLlmTest
 */
class SimpleTaskLlmTest {

    private static HikariDataSource dataSource;
    private static CompiledGraph<MainState> graph;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = SimpleTaskLlmTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }

        String apiKey         = props.getProperty("google.ai.gemini.api-key");
        String modelName      = props.getProperty("google.ai.gemini.model-name");
        String embeddingModel = props.getProperty("google.ai.gemini.embedding-model-name");
        String tavilyApiKey   = props.getProperty("tavily.api-key");

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(props.getProperty("spring.datasource.url"));
        hikari.setUsername(props.getProperty("spring.datasource.username").strip());
        hikari.setPassword(props.getProperty("spring.datasource.password").strip());
        dataSource = new HikariDataSource(hikari);

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        GeminiEmbeddingClient embeddingClient = new GeminiEmbeddingClient(apiKey, embeddingModel, 768);

        TavilyClient tavily = new TavilyClient(tavilyApiKey);
        ToolRegistry toolRegistry = new ToolRegistry(List.of(
                new SearchCoursesTool(jdbc, embeddingClient),
                new GetCourseDetailsTool(jdbc),
                new FilterCoursesTool(jdbc),
                new FindCoursesByPrerequisiteTool(jdbc),
                new GetCourseSectionsTool(jdbc),
                new GetGraduationRequirementsTool(jdbc),
                new FindCoursesByInstructorTool(jdbc),
                new SearchRedditTool(tavily),
                new SearchRateMyProfessorTool(tavily)
        ));

        graph = ParentGraph.build(
                new GeminiRouterClient(apiKey, modelName),
                new GeminiAgentClient(apiKey, modelName),
                toolRegistry);
    }

    @AfterAll
    static void tearDown() {
        if (dataSource != null) dataSource.close();
    }

    private MainState ask(String userInput) throws Exception {
        MainState state = graph.invoke(Map.of("userInput", userInput)).get();
        System.out.println("Q: " + userInput);
        System.out.println("A: " + state.response());
        System.out.println("---");
        return state;
    }

    @ParameterizedTest(name = "[full pipeline] \"{0}\"")
    @MethodSource("com.college_advisor.service.Nodes.router.RouterLlmTest#simpleTaskInputs")
    void shouldProduceNonEmptyResponse(String input) throws Exception {
        MainState state = ask(input);
        assertNotNull(state.response(), "response 不应为 null");
        assertFalse(state.response().isBlank(), "response 不应为空");
    }
}
