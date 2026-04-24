package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.ExecutionSubGraphNode;

import com.college_advisor.service.agent.ReactAgent;
import com.college_advisor.service.graph.nodes.executionNodes.ExecutionSubgraph;
import com.college_advisor.service.graph.state.ErrorState.ErrorContext;
import com.college_advisor.service.graph.state.ErrorState.ErrorInfo;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.tools.ToolRegistry;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ExecutionSubgraphNode implements NodeAction<MainState> {

    private final CompiledGraph<SubgraphState> subgraph;

    /** Skeleton / test mode. */
    public ExecutionSubgraphNode() throws Exception {
        this.subgraph = ExecutionSubgraph.build();
    }

    /** Production mode. */
    public ExecutionSubgraphNode(ReactAgent reactAgent, ToolRegistry toolRegistry) throws Exception {
        this.subgraph = ExecutionSubgraph.build(reactAgent, toolRegistry);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[execution_subgraph] executing");
        SubgraphState result = subgraph.invoke(
                Map.of("plan",      state.taskContext().plan(),
                       "userInput", state.userInput())
        ).get();

        if (result.currentError() != null) {
            ErrorInfo inner = result.currentError();
            ErrorInfo err = new ErrorInfo("execution_subgraph", inner.type, inner.message, false);
            return Map.of(
                    "errorContext", new ErrorContext(err, state.errorContext().nodeRetries(), "fatal_error"),
                    "nodeHistory",  "execution_subgraph"
            );
        }

        String subgraphResponse = result.response();
        return Map.of(
                "response",    subgraphResponse,
                "taskContext", state.taskContext().withResult(subgraphResponse),
                "nodeHistory", "execution_subgraph"
        );
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "fatal_error";
        return "output";
    }
}
