package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.ExecutionSubGraphNode;

import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ExecutionSubgraphNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[execution_subgraph] executing (stub)");
        return Map.of(
            "results", Map.of("t1", "假结果"),
            "executionStatus", "success",
            "response", "已为您生成执行计划并完成处理，请查看结果。",
            "nodeHistory", "execution_subgraph"
        );
    }

    public String route(MainState state) throws Exception {
        return "failed".equals(state.executionStatus()) ? "error_handler" : "output";
    }
}
