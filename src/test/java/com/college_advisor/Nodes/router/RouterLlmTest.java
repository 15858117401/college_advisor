package com.college_advisor.Nodes.router;

import com.college_advisor.service.graph.client.GeminiRouterClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Live tests for the Gemini-based router classification.
 * Hits the real API — requires application-local.properties on the classpath.
 * Does NOT start Spring or run the graph; only exercises GeminiRouterClient.classify().
 */
class RouterLlmTest {

    private static GeminiRouterClient client;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = RouterLlmTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }
        String apiKey    = props.getProperty("google.ai.gemini.api-key");
        String modelName = props.getProperty("google.ai.gemini.model-name");
        client = new GeminiRouterClient(apiKey, modelName);
    }

    @ParameterizedTest(name = "[clarify] \"{0}\"")
    @CsvSource({
            "帮帮我",
            "随便",
            "你看着办",
            "我不知道",
            "今天天气怎么样",
    })
    void shouldRouteToClarify(String input) {
        assertEquals("clarify", client.classify(input));
    }

    @ParameterizedTest(name = "[react_agent] \"{0}\"")
    @CsvSource({
            "我的GPA是多少",
            "CS 301 几学分",
            "如果这学期都拿A，GPA会到多少",
            "CS 301 这门课谁教",
            "什么是prerequisite",
    })
    void shouldRouteToReactAgent(String input) {
        assertEquals("react_agent", client.classify(input));
    }

    @ParameterizedTest(name = "[build_single_plan] \"{0}\"")
    @CsvSource({
            "帮我推荐下学期选课",
            "推荐3门ML方向的课",
            "排一下我下学期的课表",
            "我想提高GPA，帮我制定计划",
            "查一下教Smith教授怎么样",
    })
    void shouldRouteToBuildSinglePlan(String input) {
        assertEquals("build_single_plan", client.classify(input));
    }

    @ParameterizedTest(name = "[planner] \"{0}\"")
    @CsvSource({
            "推荐3门课然后再排课表",
            "推荐课，顺便查查教授评价",
            "帮我选课再算算GPA会怎样",
            "规划下学期，然后算出预期GPA",
    })
    void shouldRouteToPlanner(String input) {
        assertEquals("planner", client.classify(input));
    }
}
