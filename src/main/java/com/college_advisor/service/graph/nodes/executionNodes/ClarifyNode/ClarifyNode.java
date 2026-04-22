package com.college_advisor.service.graph.nodes.executionNodes.ClarifyNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ClarifyNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[clarify] executing");
        return Map.of("response", "AI: 请问您具体想了解什么专业方向？", "nodeHistory", "clarify");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "output";
    }
}
