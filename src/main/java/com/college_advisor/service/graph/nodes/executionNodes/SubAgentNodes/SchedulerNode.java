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

public class SchedulerNode implements NodeAction<SubgraphState> {

    private static final String SYSTEM_PROMPT = """
            You are a course scheduling specialist for a statistics department.
            Based on the student's goal and constraints, retrieve section details (CRN, times, instructors)
            and build a conflict-free weekly schedule. Check for time overlaps and present the final
            schedule in a clear, structured format.
            """;

    private final ReactAgent reactAgent;
    private final ToolRegistry toolRegistry;

    public SchedulerNode(ReactAgent reactAgent, ToolRegistry toolRegistry) {
        this.reactAgent   = reactAgent;
        this.toolRegistry = toolRegistry;
    }

    public SchedulerNode() {
        this(null, null);
    }

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        System.out.println("[scheduler] executing");

        String taskId = state.currentTaskId();

        if (reactAgent == null) {
            return Map.of(
                    "taskResults", new TaskResult(taskId, "stub result"),
                    "nodeHistory", "scheduler"
            );
        }

        PlanTask task = findTask(state, taskId);
        String prompt = buildPrompt(task);
        try {
            String result = reactAgent.run(task.goal(), toolRegistry.all(), prompt);
            return Map.of(
                    "taskResults", new TaskResult(taskId, result),
                    "nodeHistory",  "scheduler"
            );
        } catch (Exception e) {
            boolean retryable = !(e instanceof IllegalStateException);
            ErrorInfo err = new ErrorInfo("scheduler", e.getClass().getSimpleName(), e.getMessage(), retryable);
            ErrorContext ctx = state.errorContext();
            return Map.of(
                    "errorContext", new ErrorContext(err, ctx.nodeRetries(), "subgraph_error_handler"),
                    "nodeHistory",  "scheduler"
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
