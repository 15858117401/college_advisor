package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.graph.state.Plan;
import com.college_advisor.service.graph.state.PlanTask;
import com.college_advisor.service.graph.state.ErrorState.ErrorContext;
import com.college_advisor.service.graph.state.ErrorState.ErrorInfo;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class DispatcherNode implements NodeAction<SubgraphState> {

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        try {
            PlanTask ready = findReadyTask(state);
            System.out.println("[dispatcher] dispatching: " + ready.id() + " (" + ready.taskType() + ")");
            return Map.of("currentTaskId", ready.id(), "nodeHistory", "dispatcher");
        } catch (IllegalStateException e) {
            ErrorInfo err = new ErrorInfo("dispatcher", "IllegalStateException", e.getMessage(), false);
            return Map.of(
                    "errorContext", new ErrorContext(err, state.errorContext().nodeRetries(), "subgraph_error_handler"),
                    "nodeHistory",  "dispatcher"
            );
        }
    }

    public String route(SubgraphState state) throws Exception {
        if (state.currentError() != null) return "subgraph_error_handler";
        String taskId = state.currentTaskId();
        return state.plan().chains().stream()
                .flatMap(List::stream)
                .filter(t -> t.id().equals(taskId))
                .findFirst()
                .map(PlanTask::taskType)
                .orElse("subgraph_output");
    }

    private PlanTask findReadyTask(SubgraphState state) {
        List<String> completed = state.completedTaskIds();
        for (List<PlanTask> chain : state.plan().chains()) {
            for (int i = 0; i < chain.size(); i++) {
                PlanTask task = chain.get(i);
                if (completed.contains(task.id())) continue;
                boolean prevDone = (i == 0) || completed.contains(chain.get(i - 1).id());
                if (prevDone) return task;
                break;
            }
        }
        throw new IllegalStateException("[dispatcher] no ready task found — completed: " + completed);
    }
}
