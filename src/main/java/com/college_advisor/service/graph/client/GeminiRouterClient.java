package com.college_advisor.service.graph.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

public class GeminiRouterClient {

    private static final Set<String> VALID_ROUTES =
            Set.of("clarify", "react_agent", "build_single_plan", "planner");

    private static final String ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";

    private final String apiKey;
    private final String modelName;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public GeminiRouterClient(String apiKey, String modelName) {
        this.apiKey     = apiKey;
        this.modelName  = modelName;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.mapper = new ObjectMapper();
    }

    /**
     * Classifies userInput into one of: clarify, react_agent, build_single_plan, planner.
     * Falls back to "react_agent" on any error.
     */
    public String classify(String userInput) {
        try {
            return callGemini(userInput);
        } catch (Exception e) {
            System.err.println("[GeminiRouterClient] classification failed, defaulting to react_agent: " + e.getMessage());
            return "react_agent";
        }
    }

    private String callGemini(String userInput) throws Exception {
        String url  = String.format(ENDPOINT_TEMPLATE, modelName, apiKey);
        String body = buildRequestBody(userInput);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(30))
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            System.err.println("[GeminiRouterClient] HTTP " + response.statusCode() + ": " + response.body());
            return "react_agent";
        }

        return parseRoute(response.body());
    }

    private String buildRequestBody(String userInput) throws Exception {
        String promptText = buildPrompt(userInput);

        // Use ObjectMapper to safely handle all characters in userInput
        ObjectNode root = mapper.createObjectNode();

        ObjectNode part = mapper.createObjectNode();
        part.put("text", promptText);

        ArrayNode parts = mapper.createArrayNode();
        parts.add(part);

        ObjectNode content = mapper.createObjectNode();
        content.set("parts", parts);

        ArrayNode contents = mapper.createArrayNode();
        contents.add(content);
        root.set("contents", contents);

        ObjectNode genConfig = mapper.createObjectNode();
        genConfig.put("temperature", 0);
        genConfig.put("maxOutputTokens", 50);
        // Disable thinking: for a 1-word classification task thinking adds latency and burns tokens
        ObjectNode thinkingConfig = mapper.createObjectNode();
        thinkingConfig.put("thinkingBudget", 0);
        genConfig.set("thinkingConfig", thinkingConfig);
        root.set("generationConfig", genConfig);

        return mapper.writeValueAsString(root);
    }

    private String buildPrompt(String userInput) {
        return """
                You are a query classifier for a college advising system.
                Classify the following student query into exactly one of these four categories:
                clarify, react_agent, build_single_plan, composite_task.

                Rules:
                - clarify: ambiguous input, off-topic, or no clear intent (e.g. "帮帮我", "随便", "今天天气怎么样")
                - react_agent: simple data lookup or calculation requiring 1-2 tool calls
                  (e.g. "我的GPA是多少", "CS 301 几学分", "如果都拿A GPA会到多少")
                - build_single_plan: requires sub-agent reasoning chain — course recommendation,
                  schedule building, GPA projection, single goal needing multi-step planning
                  (e.g. "帮我推荐下学期选课", "排一下我下学期的课表", "查一下教授Smith怎么样")
                - composite_task: multiple distinct goals connected by 然后/再/顺便/并且/and then/also
                  (e.g. "推荐课然后再排课表", "推荐课，顺便查查教授评价", "帮我选课再算算GPA会怎样")

                When uncertain, prefer the lighter branch: react_agent over build_single_plan.
                Respond with ONLY the category name, nothing else.

                Query: "%s"
                """.formatted(userInput);
    }

    private String parseRoute(String responseBody) throws Exception {
        JsonNode root = mapper.readTree(responseBody);
        String text = root
                .path("candidates").get(0)
                .path("content")
                .path("parts").get(0)
                .path("text")
                .asText("")
                .strip()
                .toLowerCase();

        // The model returns "composite_task"; map it to the graph node name "planner"
        if (text.equals("composite_task")) return "planner";

        return VALID_ROUTES.contains(text) ? text : "react_agent";
    }
}
