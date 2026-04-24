package com.college_advisor.service.graph.nodes.executionNodes.PlanNode.SingleTaskNode;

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

public class SingleTaskNode implements NodeAction<MainState> {

    private static final String SYSTEM_PROMPT = """
            You are a task planner for a college advising system.
            Given a student request, produce a JSON plan with EXACTLY ONE task.
            Output ONLY valid JSON — no markdown fences, no explanation.

            Available task types:
            - "recommender"    : recommend courses based on interests, background, or GPA
            - "scheduler"      : build a conflict-free schedule given specific courses or time constraints
            - "course_planner" : map out a single or multi-semester degree plan to meet graduation requirements

            Output format:
            
              "id": "t1",
              "taskType": "<recommender|scheduler|course_planner>",
              "goal": "<one specific actionable sentence>",
              "constraints": ["<constraint>"]
         

            Rules:
            - "goal" must be specific and actionable, derived directly from the student's request.
            - "constraints" captures hard limits or filters (can be empty []).
            """;

    private final GeminiAgentClient agentClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public SingleTaskNode(GeminiAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    public SingleTaskNode() {
        this(null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[build_single_plan] executing");

        if (agentClient == null) {
            Plan stub = new Plan(List.of(List.of(new PlanTask(
                    "t1", "recommender", state.userInput(), List.of()))));
            return Map.of("taskContext", state.taskContext().withPlan(stub), "nodeHistory", "build_single_plan");
        }

        List<ConversationMessage> messages = List.of(ConversationMessage.user(state.userInput()));
        GeminiAgentResponse response = agentClient.chat(messages, List.of(), SYSTEM_PROMPT);

        Plan plan = parsePlan(response.getText(), state.userInput());
        System.out.println("[build_single_plan] plan: " + mapper.writeValueAsString(plan));
        return Map.of("taskContext", state.taskContext().withPlan(plan), "nodeHistory", "build_single_plan");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }

    private Plan parsePlan(String text, String fallbackUserInput) {
        try {
            String cleaned = stripFences(text);
            PlanTask task = mapper.readValue(cleaned, PlanTask.class);
            return new Plan(List.of(List.of(task)));
        } catch (Exception e) {
            System.err.println("[build_single_plan] failed to parse task JSON, using fallback: " + e.getMessage());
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
