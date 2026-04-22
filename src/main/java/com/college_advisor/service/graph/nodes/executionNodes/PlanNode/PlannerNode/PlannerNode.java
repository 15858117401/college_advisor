package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.PlannerNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class PlannerNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[planner] executing");
        return Map.of("plan", "复合 plan 造好了", "nodeHistory", "planner");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }
}
