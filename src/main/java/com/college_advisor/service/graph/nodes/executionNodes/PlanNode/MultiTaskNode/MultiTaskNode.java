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
            Given a student request with multiple advising goals, produce a JSON plan with multiple tasks.
            Output ONLY valid JSON — no markdown fences, no explanation.

            Available task types:
            - "recommender"    : recommend courses based on interests, background, or GPA
            - "scheduler"      : build a conflict-free schedule given specific courses, sections, or time constraints
            - "course_planner" : single or multi-semester degree planning to meet graduation requirements

            JSON schema:
            {
              "tasks": [
                {
                  "id": "t1",
                  "taskType": "<recommender|scheduler|course_planner>",
                  "goal": "<specific actionable sentence>",
                  "constraints": ["<constraint>"],
                  "dependsOn": []
                },
                {
                  "id": "t2",
                  "taskType": "...",
                  "goal": "...",
                  "constraints": [],
                  "dependsOn": ["t1"]
                }
              ]
            }

            Rules:
            - Each task gets a unique id ("t1", "t2", ...).
            - "goal" must be specific and actionable, derived from the student's request.
            - "constraints" captures quantitative limits or filters (can be empty []).
            - "dependsOn" lists IDs of tasks that MUST complete before this one.
            - Only add a dependency when the task genuinely needs the output of another task.
            - Tasks with no dependencies can run immediately — list them first.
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
            Plan stub = new Plan(List.of(new PlanTask(
                    "t1", "recommender", state.userInput(), List.of(), List.of())));
            return Map.of("plan", stub, "nodeHistory", "planner");
        }

        List<ConversationMessage> messages = List.of(ConversationMessage.user(state.userInput()));
        GeminiAgentResponse response = agentClient.chat(messages, List.of(), SYSTEM_PROMPT);

        Plan plan = parsePlan(response.getText(), state.userInput());
        System.out.println("[planner] plan: " + mapper.writeValueAsString(plan));
        return Map.of("plan", plan, "nodeHistory", "planner");
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "execution_subgraph";
    }

    private Plan parsePlan(String text, String fallbackUserInput) {
        try {
            return Plan.fromJson(text, mapper);
        } catch (Exception e) {
            System.err.println("[planner] failed to parse plan JSON, using fallback: " + e.getMessage());
            return new Plan(List.of(new PlanTask(
                    "t1", "recommender", fallbackUserInput, List.of(), List.of())));
        }
    }
}
