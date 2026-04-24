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

public class RecommenderNode implements NodeAction<SubgraphState> {

    private static final String SYSTEM_PROMPT = """
            You are a course recommendation specialist for a statistics department.
            Based on the student's goal and constraints, search for and recommend suitable courses.
            Use the available tools to retrieve course information. Provide a clear, concise recommendation
            with brief justifications for each suggested course.
            """;

    private final ReactAgent reactAgent;
    private final ToolRegistry toolRegistry;

    public RecommenderNode(ReactAgent reactAgent, ToolRegistry toolRegistry) {
        this.reactAgent   = reactAgent;
        this.toolRegistry = toolRegistry;
    }

    public RecommenderNode() {
        this(null, null);
    }

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        System.out.println("[recommender] executing");

        String taskId = state.currentTaskId();

        if (reactAgent == null) {
            return Map.of(
                    "taskResults",  new TaskResult(taskId, "stub result"),
                    "nodeHistory",  "recommender"
            );
        }

        PlanTask task = findTask(state, taskId);
        String prompt = buildPrompt(task);
        try {
            String result = reactAgent.run(task.goal(), toolRegistry.all(), prompt);
            return Map.of(
                    "taskResults", new TaskResult(taskId, result),
                    "nodeHistory",  "recommender"
            );
        } catch (Exception e) {
            boolean retryable = !(e instanceof IllegalStateException);
            ErrorInfo err = new ErrorInfo("recommender", e.getClass().getSimpleName(), e.getMessage(), retryable);
            ErrorContext ctx = state.errorContext();
            return Map.of(
                    "errorContext", new ErrorContext(err, ctx.nodeRetries(), "subgraph_error_handler"),
                    "nodeHistory",  "recommender"
            );
        }
    }

    public String route(SubgraphState state) throws Exception {
        if (state.currentError() != null) return "subgraph_error_handler";
        return allTasksDone(state) ? "subgraph_output" : "dispatcher";
    }

    private PlanTask findTask(SubgraphState state, String taskId) {
        return state.plan().chains().stream()
                .flatMap(List::stream)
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
        return state.plan().chains().stream()
                .flatMap(List::stream)
                .allMatch(t -> completed.contains(t.id()));
    }
}
