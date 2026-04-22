package com.college_advisor;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@ActiveProfiles("local")
class CollegeAdvisorApplicationTests {

    @Autowired
    CompiledGraph<MainState> graph;

    @Test
    void contextLoads() {
    }

    @ParameterizedTest(name = "[full spring] \"{0}\"")
//    @MethodSource("com.college_advisor.service.Nodes.router.RouterLlmTest#reactAgentInputs")
    @MethodSource("com.college_advisor.service.Nodes.ClarifyNode.ClarifyNodeLlmTest#clarifyInputs")
//    @MethodSource("TODO: build_single_plan inputs")
//    @MethodSource("TODO: planner inputs")
    void shouldProduceNonEmptyResponse(String input) throws Exception {
        MainState state = graph.invoke(Map.of("userInput", input)).get();
        System.out.println("Q: " + input);
        System.out.println("A: " + state.response());
        System.out.println("---");
        assertNotNull(state.response());
        assertFalse(state.response().isBlank());
    }
}
