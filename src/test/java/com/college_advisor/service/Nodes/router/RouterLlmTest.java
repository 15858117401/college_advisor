package com.college_advisor.service.Nodes.router;

import com.college_advisor.service.graph.client.GeminiRouterClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.InputStream;
import java.util.Properties;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Live tests for the Gemini-based router classification.
 * {@link #reactAgentInputs()} is also consumed by {@code ReactAgentLlmTest} to keep test cases in sync.
 * Four entry points only: one parameterized test per route label.
 */
public class RouterLlmTest {

    private static GeminiRouterClient client;

    @BeforeAll
    static void setUp() throws Exception {
        Properties props = new Properties();
        try (InputStream in = RouterLlmTest.class.getClassLoader()
                .getResourceAsStream("application-local.properties")) {
            props.load(in);
        }
        client = new GeminiRouterClient(
                props.getProperty("google.ai.gemini.api-key"),
                props.getProperty("google.ai.gemini.model-name"));
    }

    /** All inputs expected to route to {@code react_agent} — keep in sync with ReactAgentLlmTest. */
    public static Stream<String> reactAgentInputs() {
        return Stream.of(
                "What is STAT 432 and Is STAT 432 hard and How many credits is STAT 107",
                "What are the prerequisites for STAT 400 and How many credits is STAT 425, and What is the average GPA in STAT 410 and Does STAT 433 require attendance",
                "After taking STAT 107 what courses can I take",
                "Which courses list STAT 400 as a prerequisite",
                "After I finish STAT 400 what courses can I enroll in next",
                "Which statistics courses are low difficulty",
                "Are there courses with a relatively high average GPA",
                "Are there courses that do not require attendance",
                "Which courses are required",
                "Are there any courses about machine learning",
                "Are there courses related to probability theory",
                "Are there courses that teach Python",
                "Are there courses about Bayesian statistics",
                "When does STAT 432 meet",
                "Who teaches STAT 400, and What is the CRN for STAT 425, and What are the graduation requirements for the STAT major",
                "Which required courses does the statistics major include, and What is a prerequisite, If I get all A's this semester what will my GPA be"
        );
    }

    @ParameterizedTest(name = "[react_agent] \"{0}\"")
    @MethodSource("reactAgentInputs")
    void shouldRouteToReactAgent(String input) {
        assertEquals("react_agent", client.classify(input));
    }


    @ParameterizedTest(name = "[clarify] \"{0}\"")
    @CsvSource({
            "Help me",
            "Whatever you think is best",
            "You decide for me",
            "I don't know",
            "Anything is fine",
            "Can you help me",
            "I have a question",
            "What is the weather today",
            "Hello",
            "What is 1 plus 1",
            "Recommend a movie",
            "I want to learn",
            "Look something up for me",
    })
    void shouldRouteToClarify(String input) {
        assertEquals("clarify", client.classify(input));
    }


    @ParameterizedTest(name = "[build_single_plan] \"{0}\"")
    @CsvSource({
            "Help me choose courses for next semester",
            "Recommend 3 courses in machine learning",
            "I want to study data science, recommend some courses",
            "Find me an easy elective",
            "I want to switch into statistics, what courses do I need to take",
            "Build my course schedule for next semester",
            "I want to take 4 courses next term, help me balance them",
            "Help me plan a light course schedule",
            "Look up how good Professor Smith is",
            "Is Professor Wang's class worth taking",
            "I want to raise my GPA, help me make a plan",
            "I want to make Dean's List, what courses should I take",
    })
    void shouldRouteToBuildSinglePlan(String input) {
        assertEquals("build_single_plan", client.classify(input));
    }

    @ParameterizedTest(name = "[planner] \"{0}\"")
    @CsvSource({
            "Recommend 3 courses then build my schedule",
            "Help me pick courses, then help me plan my timetable",
            "Help me pick courses then tell me what happens to my GPA",
            "Recommend courses, and also look up professor reviews",
            "Recommend electives and simultaneously help me schedule them",
            "Look up Professor Smith and recommend courses he teaches",
            "Plan next semester then project my expected GPA",
            "Recommend courses and make a plan to improve my GPA",
            "After I choose my courses help me evaluate the professors",
    })
    void shouldRouteToPlanner(String input) {
        assertEquals("planner", client.classify(input));
    }
}
