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
            - "recommender"    : student wants course recommendations based on interests, background, or GPA
            - "scheduler"      : student wants a conflict-free schedule given specific courses, sections, or time constraints
            - "course_planner" : student wants single or multi-semester degree planning to meet graduation requirements

            JSON schema:
            {
              "tasks": [
                {
                  "id": "t1",
                  "taskType": "<recommender|scheduler|course_planner>",
                  "goal": "<one specific actionable sentence describing what to accomplish>",
                  "constraints": ["<constraint>"],
                  "dependsOn": []
                }
              ]
            }

            Rules:
            - "goal" must be a specific, actionable sentence derived from the student's request.
            - "constraints" captures quantitative limits or filters (can be empty []).
            - "dependsOn" must always be [] for a single-task plan.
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
            Plan stub = new Plan(List.of(new PlanTask(
                    "t1", "recommender", state.userInput(), List.of(), List.of())));
            return Map.of("plan", stub, "nodeHistory", "build_single_plan");
        }

        List<ConversationMessage> messages = List.of(ConversationMessage.user(state.userInput()));
        GeminiAgentResponse response = agentClient.chat(messages, List.of(), SYSTEM_PROMPT);

        Plan plan = parsePlan(response.getText(), state.userInput());
        System.out.println("[build_single_plan] plan: " + mapper.writeValueAsString(plan));
        return Map.of("plan", plan, "nodeHistory", "build_single_plan");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }

    private Plan parsePlan(String text, String fallbackUserInput) {
        try {
            return Plan.fromJson(text, mapper);
        } catch (Exception e) {
            System.err.println("[build_single_plan] failed to parse plan JSON, using fallback: " + e.getMessage());
            return new Plan(List.of(new PlanTask(
                    "t1", "recommender", fallbackUserInput, List.of(), List.of())));
        }
    }
}
