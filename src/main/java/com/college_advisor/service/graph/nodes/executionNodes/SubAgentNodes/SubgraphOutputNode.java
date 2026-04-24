package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.graph.state.SubgraphState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class SubgraphOutputNode implements NodeAction<SubgraphState> {

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        System.out.println("[subgraph_output] finalizing execution result");
        return Map.of("nodeHistory", "subgraph_output");
    }
}
