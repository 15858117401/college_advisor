package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.ExecutionSubGraphNode;

import com.college_advisor.service.graph.nodes.executionNodes.ExecutionSubgraph;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.SubgraphState;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ExecutionSubgraphNode implements NodeAction<MainState> {

    private final CompiledGraph<SubgraphState> subgraph;

    public ExecutionSubgraphNode() throws Exception {
        this.subgraph = ExecutionSubgraph.build();
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[execution_subgraph] executing");
        SubgraphState result = subgraph.invoke(
                Map.of("plan",      state.taskContext().plan(),
                       "userInput", state.userInput())
        ).get();
        String response = result.<String>value("response").orElse("");
        return Map.of(
                "response",    response,
                "taskContext", state.taskContext().withResult(response),
                "nodeHistory", "execution_subgraph"
        );
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "output";
    }
}
