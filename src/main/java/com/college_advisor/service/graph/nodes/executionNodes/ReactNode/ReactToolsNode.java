package com.college_advisor.service.graph.nodes.executionNodes.ReactNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ReactToolsNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[react_tools] executing");
        return Map.of("nodeHistory", "react_tools");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "react_agent";
    }
}
