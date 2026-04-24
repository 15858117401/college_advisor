package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.MultiTaskNode;

import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.graph.state.Plan;
import com.college_advisor.service.graph.state.PlanTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class MultiTaskNode implements NodeAction<MainState> {

    private static final String SYSTEM_PROMPT = """
            You are a task planner for a STAT-major college advising system.
            Decompose the student request into a JSON plan.
            Output ONLY valid JSON — no markdown fences, no explanation.

            === AGENTS ===

            "recommender"  — preference-driven, short-term
              Selects courses based on student interests, GPA target, workload preference, or
              elective needs. Does NOT enforce graduation requirements or prerequisite chains.
              Output: ranked list of specific course codes with justifications.

            "scheduler"  — timetable builder
              Takes specific course codes and builds a conflict-free weekly timetable.
              Cannot run without course codes — if courses are not yet decided, recommender
              or course_planner MUST run first in the same chain.
              Output: weekly schedule with CRN, days, times, instructor.

            "course_planner"  — requirement-driven, long-term
              Maps graduation requirements and prerequisite chains into a semester-by-semester
              sequence. Handles what MUST be taken and in what order — non-negotiable.
              Can offer multiple valid path variations where flexibility exists.
              Output: multi-semester degree plan satisfying all requirements.

            === PRIORITY & ORDERING ===

            course_planner takes priority over recommender — graduation requirements are hard
            constraints; student preferences are flexible.

            When both appear in the same chain:
              course_planner FIRST (establishes the required framework),
              then recommender fills elective slots within that framework.

            === CHAIN STRUCTURE ===

            Same chain  → tasks are sequential; each receives the previous task's output.
            Separate chains → tasks are independent.

            Use same chain when output of one feeds the next.
            Use separate chains when goals are fully independent.

            === EXAMPLES ===

            "Recommend courses for next semester then build a schedule"
            → recommender → scheduler (same chain, scheduler needs course codes):
            {"chains":[[
              {"id":"t1","taskType":"recommender","goal":"...","constraints":[]},
              {"id":"t2","taskType":"scheduler","goal":"...","constraints":[]}
            ]]}

            "Recommend next semester courses AND map out my full degree"
            → two independent scopes → separate chains:
            {"chains":[
              [{"id":"t1","taskType":"recommender","goal":"...","constraints":[]}],
              [{"id":"t2","taskType":"course_planner","goal":"...","constraints":[]}]
            ]}

            "Plan my degree and also recommend electives to fill the open slots"
            → course_planner first (requirements), recommender fills gaps (same chain):
            {"chains":[[
              {"id":"t1","taskType":"course_planner","goal":"...","constraints":[]},
              {"id":"t2","taskType":"recommender","goal":"fill elective slots within the plan","constraints":[]}
            ]]}

            Rules:
            - Unique ids starting from "t1".
            - "goal" must be specific and actionable.
            - "constraints" captures hard limits (e.g. "no 8am sections") — can be [].
            """;

    private final ChatModel model;
    private final ObjectMapper mapper = new ObjectMapper();

    public MultiTaskNode(ChatModel model) {
        this.model = model;
    }

    public MultiTaskNode() {
        this(null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[planner] executing");

        if (model == null) {
            Plan stub = new Plan(List.of(List.of(new PlanTask(
                    "t1", "recommender", state.userInput(), List.of()))));
            return Map.of("taskContext", state.taskContext().withPlan(stub), "nodeHistory", "planner");
        }

        var response = model.chat(ChatRequest.builder()
                .messages(List.of(
                        SystemMessage.from(SYSTEM_PROMPT),
                        UserMessage.from(state.userInput())))
                .build());

        Plan plan = parsePlan(response.aiMessage().text(), state.userInput());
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
