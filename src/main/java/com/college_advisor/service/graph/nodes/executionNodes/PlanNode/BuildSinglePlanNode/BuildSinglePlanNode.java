package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.BuildSinglePlanNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class BuildSinglePlanNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[build_single_plan] executing");
        return Map.of("plan", "单任务 plan 造好了", "nodeHistory", "build_single_plan");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }
}
