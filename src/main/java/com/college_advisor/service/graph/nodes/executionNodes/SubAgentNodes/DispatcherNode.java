package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.Plan;
import com.college_advisor.service.graph.state.PlanTask;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class DispatcherNode implements NodeAction<MainState> {

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        PlanTask ready = findReadyTask(state);
        System.out.println("[dispatcher] dispatching: " + ready.id() + " (" + ready.taskType() + ")");
        return Map.of("currentTaskId", ready.id(), "nodeHistory", "dispatcher");
    }

    public String route(MainState state) throws Exception {
        String taskId = state.currentTaskId();
        return state.plan().tasks().stream()
                .filter(t -> t.id().equals(taskId))
                .findFirst()
                .map(PlanTask::taskType)
                .orElse("subgraph_output");
    }

    private PlanTask findReadyTask(MainState state) {
        Plan plan = state.plan();
        List<String> completed = state.completedTaskIds();
        return plan.tasks().stream()
                .filter(t -> !completed.contains(t.id()))
                .filter(t -> completed.containsAll(t.dependsOn()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "[dispatcher] no ready task found — completed: " + completed));
    }
}
