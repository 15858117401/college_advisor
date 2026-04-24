package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.graph.state.TaskResult;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;
import java.util.stream.Collectors;

public class SubgraphOutputNode implements NodeAction<SubgraphState> {

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        System.out.println("[subgraph_output] finalizing execution result");
        String combined = state.taskResults().stream()
                .map(TaskResult::result)
                .filter(r -> r != null && !r.isBlank())
                .collect(Collectors.joining("\n\n"));
        return Map.of(
                "response",    combined.isBlank() ? "（no result）" : combined,
                "nodeHistory", "subgraph_output"
        );
    }
}
