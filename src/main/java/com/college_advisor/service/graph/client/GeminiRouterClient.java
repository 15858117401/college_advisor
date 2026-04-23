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
            Set.of("clarify", "simple_task", "build_single_plan", "planner");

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
     * Classifies userInput into one of: clarify, simple_task, build_single_plan, planner.
     * Falls back to "simple_task" on any error.
     */
    public String classify(String userInput) {
        try {
            return callGemini(userInput);
        } catch (Exception e) {
            System.err.println("[GeminiRouterClient] classification failed, defaulting to simple_task: " + e.getMessage());
            return "simple_task";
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
            return "simple_task";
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
        genConfig.put("maxOutputTokens", 800);  // CoT reasoning output needs room
        root.set("generationConfig", genConfig);

        return mapper.writeValueAsString(root);
    }

    private String buildPrompt(String userInput) {
        return """
                You route messages for a college-advising assistant (courses, credits, prerequisites, enrollment, sections/CRN, instructors, GPA, graduation requirements, majors). The student message may be in any language.

                Reply with brief reasoning, then a single final line exactly in this form (lowercase label):
                Category: <clarify|planner|build_single_plan|simple_task>

                Apply rules in order — the first matching rule decides the label:

                1) clarify — Off-topic for this bot, empty pleasantries, or too underspecified to retrieve anything meaningful (e.g. generic “help me”, “anything is fine”, “I have a question” with no subject, or “look something up for me / I want to study” with no topic). Movie or weather trivia, pure arithmetic riddles unrelated to advising, etc.

                2) planner — Two or more separable high-level advising outcomes in one request, chained or bundled: recommending courses, building/tuning a schedule, judging whether a professor/section is worth taking, drafting a GPA improvement plan, etc. Often signaled by Chinese connectors such as 然后 / 再 / 顺便 / 并且 / 同时, or clearly stacked goals in one sentence.
                Exception (NOT planner): prerequisite or enrollment-sequence questions where time/order words only describe course progression (“after finishing X, what can I take?”, reverse prerequisite lookup). Treat those as simple_task (step 3).

                3) simple_task — The request can be answered mainly with catalog lookups, filters, search, or light arithmetic, without personalized advising. Includes: attributes of a named course (credits, difficulty, description); prerequisite lists for a course; reverse prerequisites (“what requires course X?”, “after completing X what becomes available?”); objective filters/lists (difficulty, average GPA, attendance requirements, required courses); semantic “are there courses about {topic}?”; meeting times, CRN, who teaches a section; graduation requirement text; definitions; simple “if all grades are A what is GPA?”. Multiple independent factual questions in one message still count here.
                If the student is only asking for data of these kinds, choose simple_task even if another phrasing could sound like “planning”.

                4) build_single_plan — Exactly one personalized advising thread that goes beyond pure catalog retrieval: help me choose/recommend courses for my situation, build or soften my term schedule, find a subjectively “easy” elective for me, tell me whether a professor is good/worth it, map what I should take to switch majors or hit a personal GPA goal, etc.

                Tie-breakers: bundled multi-outcome advising → planner; objective filters/prerequisite facts → simple_task (step 3 before step 4); subjective recommendation or professor judgment → build_single_plan.

                Query:
                "%s"
                """.formatted(userInput);
    }

    private String parseRoute(String responseBody) throws Exception {
        JsonNode root = mapper.readTree(responseBody);
        String raw = root
                .path("candidates").get(0)
                .path("content")
                .path("parts").get(0)
                .path("text")
                .asText("")
                .toLowerCase();

        // CoT output looks like "reasoning: ...\ncategory: simple_task"
        // Extract the value after the last "category:" occurrence
        String category = raw;
        int idx = raw.lastIndexOf("category:");
        if (idx >= 0) {
            category = raw.substring(idx + "category:".length()).strip();
            // take only the first word (ignore anything after whitespace/punctuation)
            category = category.split("[\\s,\\.]")[0].strip();
        } else {
            // fallback: model returned bare word — take first token
            category = raw.strip().split("\\s+")[0];
        }

        // The model returns "composite_task"; map it to the graph node name "planner"
        if (category.equals("composite_task")) return "planner";

        return VALID_ROUTES.contains(category) ? category : "simple_task";
    }
}
