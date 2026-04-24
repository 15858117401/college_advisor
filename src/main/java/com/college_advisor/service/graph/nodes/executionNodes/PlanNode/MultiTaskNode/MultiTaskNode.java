package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.MultiTaskNode;

import com.college_advisor.service.agent.ConversationMessage;
import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiAgentResponse;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.Plan;
import com.college_advisor.service.graph.state.PlanTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class MultiTaskNode implements NodeAction<MainState> {

    private static final String SYSTEM_PROMPT = """
            You are a task planner for a college advising system.
            Given a student request with multiple advising goals, decompose it into a JSON plan.
            Output ONLY valid JSON — no markdown fences, no explanation.

            === AGENTS ===

            "recommender"
              What it does: Searches the course catalog using the student's stated interests,
              academic background, major, or GPA target. Reads course descriptions, difficulty
              ratings, and average GPA data to surface the best-fit options.
              Input it needs: student preferences or goals (e.g. "interested in machine learning",
              "want an easy elective", "need to raise GPA").
              Output it produces: a ranked list of specific course codes with one-sentence
              justifications for each recommendation.

            "scheduler"
              What it does: Takes a list of specific course codes and looks up all available
              sections (CRN, meeting days, times, instructor). Checks every combination for
              time conflicts and builds the most balanced conflict-free weekly timetable.
              Input it needs: specific course codes — it CANNOT work without them.
              If the student has not named courses, a "recommender" task MUST run first in the
              same chain so the scheduler receives the recommended codes as its input.
              Output it produces: a weekly schedule table with CRN, days, times, and instructor
              for each course.

            "course_planner"
              What it does: Retrieves the official graduation requirements for the student's
              major (required courses, credit minimums, elective rules) and the prerequisite
              chain for each required course. Lays out a semester-by-semester sequence that
              satisfies all requirements in the correct prerequisite order.
              Input it needs: the student's major or degree goal and optionally courses already
              completed.
              Output it produces: a multi-semester degree plan with courses assigned per
              semester and notes on prerequisite ordering and expected workload.

            === CHAIN STRUCTURE ===

            The plan is a list of chains. Each chain is a list of tasks.
            - Tasks inside the SAME chain run sequentially — each task receives the output of the
              previous task as additional context.
            - Tasks in SEPARATE chains run independently (in parallel).

            Use the SAME chain when one task needs the other's output.
            Use SEPARATE chains when the tasks are fully independent of each other.

            Examples:
            "Recommend courses then build my schedule"
            → recommender must run first, scheduler needs its output → SAME chain:
            {"chains": [[
              {"id":"t1","taskType":"recommender","goal":"...","constraints":[]},
              {"id":"t2","taskType":"scheduler","goal":"...","constraints":[]}
            ]]}

            "Recommend electives and also plan my full degree"
            → two independent goals → SEPARATE chains:
            {"chains": [
              [{"id":"t1","taskType":"recommender","goal":"...","constraints":[]}],
              [{"id":"t2","taskType":"course_planner","goal":"...","constraints":[]}]
            ]}

            Rules:
            - Each task gets a unique id starting from "t1".
            - "goal" must be specific and actionable, derived directly from the student's request.
            - "constraints" captures hard limits or filters (e.g. "no 8am classes") — can be [].
            """;

    private final GeminiAgentClient agentClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public MultiTaskNode(GeminiAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    public MultiTaskNode() {
        this(null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[planner] executing");

        if (agentClient == null) {
            Plan stub = new Plan(List.of(List.of(new PlanTask(
                    "t1", "recommender", state.userInput(), List.of()))));
            return Map.of("taskContext", state.taskContext().withPlan(stub), "nodeHistory", "planner");
        }

        List<ConversationMessage> messages = List.of(ConversationMessage.user(state.userInput()));
        GeminiAgentResponse response = agentClient.chat(messages, List.of(), SYSTEM_PROMPT);

        Plan plan = parsePlan(response.getText(), state.userInput());
        System.out.println("[planner] plan: " + mapper.writeValueAsString(plan));
        return Map.of("taskContext", state.taskContext().withPlan(plan), "nodeHistory", "planner");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }

    private Plan parsePlan(String text, String fallbackUserInput) {
        try {
            String cleaned = stripFences(text);
            return mapper.readValue(cleaned, Plan.class);
        } catch (Exception e) {
            System.err.println("[planner] failed to parse plan JSON, using fallback: " + e.getMessage());
            return new Plan(List.of(List.of(new PlanTask(
                    "t1", "recommender", fallbackUserInput, List.of()))));
        }
    }

    private static String stripFences(String text) {
        if (text == null) return "{}";
        String s = text.strip();
        if (s.startsWith("```")) {
            int start = s.indexOf('\n');
            int end   = s.lastIndexOf("```");
            if (start >= 0 && end > start) return s.substring(start + 1, end).strip();
        }
        return s;
    }
}
