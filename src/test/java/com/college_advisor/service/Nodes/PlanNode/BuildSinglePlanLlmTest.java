package com.college_advisor.service.Nodes.PlanNode;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.Plan;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.InputStream;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 全链路测试 SingleTaskNode：真实 LLM 路由 → 真实 plan 生成 → stop（stub subgraph，不需要 DB）。
 * 测试案例复用 RouterLlmTest#buildSinglePlanInputs。
 *
 * 运行：./mvnw test -Dtest=BuildSinglePlanLlmTest
 */
class BuildSinglePlanLlmTest {

    private static final Set<String> VALID_TASK_TYPES =
            Set.of("recommender", "scheduler", "course_planner");

    private static CompiledGraph<MainState> graph;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = BuildSinglePlanLlmTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }

        GeminiRouterClient routerClient = new GeminiRouterClient(
                props.getProperty("google.ai.gemini.api-key"),
                props.getProperty("google.ai.gemini.model-name"));

        GeminiAgentClient agentClient = new GeminiAgentClient(
                props.getProperty("google.ai.gemini.api-key"),
                props.getProperty("google.ai.gemini.model-name"));

        // 真实 router + 真实 SingleTaskNode；ExecutionSubgraph 为 stub，不需要 DB
        graph = ParentGraph.build(routerClient, agentClient);
    }

    @ParameterizedTest(name = "[build_single_plan] \"{0}\"")
    @MethodSource("com.college_advisor.service.Nodes.router.RouterLlmTest#buildSinglePlanInputs")
    void shouldProduceValidPlan(String userInput) throws Exception {
        MainState state = graph.invoke(Map.of("userInput", userInput)).get();

        Plan plan = state.plan();
        assertNotNull(plan, "plan 不应为 null");
        assertFalse(plan.tasks().isEmpty(), "plan 不应为空");
        assertEquals(1, plan.tasks().size(), "single plan 应恰好有 1 个 task");

        var task = plan.tasks().get(0);
        assertEquals("t1", task.id(), "id 应为 t1");
        assertTrue(VALID_TASK_TYPES.contains(task.taskType()),
                "taskType 应为 recommender/scheduler/course_planner，实际: " + task.taskType());
        assertNotNull(task.goal());
        assertFalse(task.goal().isBlank(), "goal 不应为空");
        assertTrue(task.dependsOn().isEmpty(), "single plan 的 dependsOn 应为空");

        System.out.println("Q:           " + userInput);
        System.out.println("taskType:    " + task.taskType());
        System.out.println("goal:        " + task.goal());
        System.out.println("constraints: " + task.constraints());
        System.out.println("---");
    }
}
