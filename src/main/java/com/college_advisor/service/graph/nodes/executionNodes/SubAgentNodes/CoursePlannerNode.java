package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.graph.state.TaskResult;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class CoursePlannerNode implements NodeAction<SubgraphState> {

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        String taskId = state.currentTaskId();
        System.out.println("[course_planner] executed (stub)");
        return Map.of(
                "taskResults", List.of(List.of(new TaskResult(taskId, "CoursePlanner agent executed successfully."))),
                "nodeHistory",  "course_planner"
        );
    }

    public String route(SubgraphState state) {
        return "dispatcher";
    }
}
