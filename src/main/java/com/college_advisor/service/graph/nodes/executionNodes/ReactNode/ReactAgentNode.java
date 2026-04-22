package com.college_advisor.service.graph.nodes.executionNodes.ReactNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ReactAgentNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[react_agent] executing");
        return Map.of("response", "AI: 这是 react_agent 的假回复", "nodeHistory", "react_agent");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        // stub 阶段固定不调 tool，直接输出
        return "output";
    }
}
