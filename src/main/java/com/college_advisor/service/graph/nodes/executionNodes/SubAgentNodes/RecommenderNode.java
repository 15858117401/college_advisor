package com.college_advisor.service.graph.nodes.executionNodes.SubAgentNodes;

import com.college_advisor.service.agent.CollegeAdvisorAgent;
import com.college_advisor.service.graph.state.PlanTask;
import com.college_advisor.service.graph.state.SubgraphState;
import com.college_advisor.service.graph.state.TaskResult;
import com.college_advisor.service.tools.CourseDataTools;
import com.college_advisor.service.tools.CourseSectionTools;
import com.college_advisor.service.tools.GraduationTools;
import com.college_advisor.service.tools.ProfessorRatingTools;
import com.college_advisor.service.tools.SkillTools;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class RecommenderNode implements NodeAction<SubgraphState> {

    private static final String SYSTEM_PROMPT = """
            You are a course recommender for STAT-major students at UIUC.
            Your job is preference-driven: recommend courses that best fit the student's
            interests, goals, GPA target, or workload constraints.
            You do NOT schedule classes or build timetables — focus only on WHAT to take, not WHEN.

            If prior task results are provided in the input (e.g. a degree plan produced by
            course_planner), treat them as authoritative context — respect required courses,
            prerequisite ordering, and any constraints already established.

            Use the available tools to look up course details, filter by attributes, and check
            graduation requirements so you know which courses are required vs elective.

            Available skills (call load_skill to get full instructions when relevant):
            - minimal_graduation: Graduate with minimum friction — low workload, async-friendly, afternoon sections
            - grad_school_prep: Prepare for graduate school — theory-heavy, research methods, professor quality

            Output a ranked list of specific course codes with a one-sentence justification for each.
            """;

    private final CollegeAdvisorAgent agent;

    /** Production constructor — builds AiServices with the exact tool subset for this agent. */
    public RecommenderNode(ChatModel model,
                           CourseDataTools courseData,
                           CourseSectionTools sections,
                           GraduationTools graduation,
                           ProfessorRatingTools profRating,
                           SkillTools skill) {
        this.agent = AiServices.builder(CollegeAdvisorAgent.class)
                .chatModel(model)
                .tools(courseData, sections, graduation, profRating, skill)
                .systemMessageProvider(memoryId -> SYSTEM_PROMPT)
                .build();
    }

    /** Stub constructor — no-op, used for skeleton/plan-only tests. */
    public RecommenderNode() {
        this.agent = null;
    }

    @Override
    public Map<String, Object> apply(SubgraphState state) throws Exception {
        String taskId = state.currentTaskId();
        System.out.println("[recommender] executing task: " + taskId);

        if (agent == null) {
            return Map.of(
                    "taskResults", List.of(List.of(new TaskResult(taskId, "Recommender agent executed successfully."))),
                    "nodeHistory", "recommender"
            );
        }

        PlanTask task = findTask(state, taskId);
        StringBuilder input = new StringBuilder();
        input.append("Goal: ").append(task.goal());
        if (!task.constraints().isEmpty()) {
            input.append("\nConstraints: ").append(task.constraints());
        }

        List<TaskResult> prior = state.taskResults().stream()
                .flatMap(List::stream)
                .toList();
        if (!prior.isEmpty()) {
            input.append("\n\nContext from prior tasks:");
            prior.forEach(r ->
                input.append("\n[").append(r.taskId()).append("]: ").append(r.result())
            );
        }

        String rawResult = agent.chat(input.toString());
        String result = (rawResult != null) ? rawResult : "(no recommendation generated)";
        return Map.of(
                "taskResults", List.of(List.of(new TaskResult(taskId, result))),
                "nodeHistory", "recommender"
        );
    }

    public String route(SubgraphState state) {
        return "dispatcher";
    }

    private PlanTask findTask(SubgraphState state, String taskId) {
        return state.plan().chains().stream()
                .flatMap(List::stream)
                .filter(t -> t.id().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Task not found: " + taskId));
    }
}
