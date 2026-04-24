package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.agent.ReactAgent;
import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.graph.state.PlanTask;
import com.college_advisor.service.graph.state.TaskResult;
import com.college_advisor.service.graph.state.ErrorState.ErrorContext;
import com.college_advisor.service.graph.state.ErrorState.ErrorInfo;
import com.college_advisor.service.tools.ToolRegistry;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class CoursePlannerNode implements NodeAction<SubgraphState> {

    private static final String SYSTEM_PROMPT = """
            You are a degree planning specialist for a statistics department.
            Based on the student's goal and constraints, retrieve graduation requirements and course
            prerequisites, then create a semester-by-semester course plan that satisfies all requirements.
            Present the plan clearly, noting prerequisite ordering and estimated workload per semester.
            """;

    private final ReactAgent reactAgent;
    private final ToolRegistry toolRegistry;

    public CoursePlannerNode(ReactAgent reactAgent, ToolRegistry toolRegistry) {
        this.reactAgent   = reactAgent;
        this.toolRegistry = toolRegistry;
    }

    public CoursePlannerNode() {
        this(null, null);
    }

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        System.out.println("[course_planner] executing");

        String taskId = state.currentTaskId();

        if (reactAgent == null) {
            return Map.of(
                    "taskResults", new TaskResult(taskId, "stub result"),
                    "nodeHistory", "course_planner"
            );
        }

        PlanTask task = findTask(state, taskId);
        String prompt = buildPrompt(task);
        try {
            String result = reactAgent.run(task.goal(), toolRegistry.all(), prompt);
            return Map.of(
                    "taskResults", new TaskResult(taskId, result),
                    "nodeHistory",  "course_planner"
            );
        } catch (Exception e) {
            boolean retryable = !(e instanceof IllegalStateException);
            ErrorInfo err = new ErrorInfo("course_planner", e.getClass().getSimpleName(), e.getMessage(), retryable);
            ErrorContext ctx = state.errorContext();
            return Map.of(
                    "errorContext", new ErrorContext(err, ctx.nodeRetries(), "subgraph_error_handler"),
                    "nodeHistory",  "course_planner"
            );
        }
    }

    public String route(SubgraphState state) throws Exception {
        if (state.currentError() != null) return "subgraph_error_handler";
        return allTasksDone(state) ? "subgraph_output" : "dispatcher";
    }

    private PlanTask findTask(SubgraphState state, String taskId) {
        return state.plan().chains().stream().flatMap(List::stream)
                .filter(t -> t.id().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Task not found: " + taskId));
    }

    private String buildPrompt(PlanTask task) {
        if (task.constraints().isEmpty()) return SYSTEM_PROMPT;
        return SYSTEM_PROMPT + "\nConstraints: " + String.join("; ", task.constraints());
    }

    private boolean allTasksDone(SubgraphState state) {
        List<String> completed = state.completedTaskIds();
        return state.plan().chains().stream().flatMap(List::stream).allMatch(t -> completed.contains(t.id()));
    }
}
