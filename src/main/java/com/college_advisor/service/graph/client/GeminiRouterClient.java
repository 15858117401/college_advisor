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
        String rules = """
                You are a router for a STAT-major advising assistant at UIUC.
                No conversation history — evaluate each message in isolation.
                The student message may be in any language.

                Think step by step, then write exactly one final line:
                Category: <clarify|simple_task|build_single_plan|planner>

                ════════════════════════════════════════════════════
                ROUTE DEFINITIONS  (check in order; first match wins)
                ════════════════════════════════════════════════════

                1. clarify
                   Purpose : Ask for more info before acting.
                   Use when :
                     • Off-topic, empty, or nonsense (greetings, trivia, arithmetic)
                     • Too vague to retrieve anything ("help me", "I have a question")
                     • Personalized request with MISSING critical context:
                         - No completed courses → "What should I take next?"
                         - No year/goal → "Recommend me courses" / "Build my schedule"
                         - GPA target but no current GPA or credit count given
                   Do NOT use if the question is answerable from the course catalog
                              without knowing who the student is.

                2. simple_task
                   Purpose : Look up data from the course catalog — no plan generated.
                   Use when :
                     • Course info  (credits, difficulty, avg GPA, workload, attendance)
                     • Prerequisite lookup — forward ("need before X") or reverse ("after X")
                     • Section details  (times, CRN, instructor, location)
                     • Course filtering  (by difficulty / GPA / workload / attendance)
                     • Semantic search  ("any courses about machine learning?")
                     • Instructor queries  ("who teaches X" / "what does Prof Y teach")
                     • Professor reputation via Reddit or Rate My Professor
                     • Comparing named courses on objective attributes
                     • Graduation requirement text
                   Do NOT use if the student asks to BUILD / ARRANGE / CREATE a schedule or plan.

                3. build_single_plan
                   Purpose : Generate one personalized advising plan.
                   Use when : Exactly ONE goal (course recommendation / schedule build /
                              degree plan / GPA target) AND the message contains enough
                              context to act on — year, STAT major, and completed courses
                              can be present anywhere in the message (explicit or implied);
                              they do not need to be a formal declaration this turn.
                   Do NOT use if :
                     • Key context is absent from the message (no courses mentioned, no year,
                       no goal) → use clarify instead
                     • Two or more separable goals are stacked → use planner instead

                4. planner
                   Purpose : Coordinate two or more separate advising outcomes.
                   Use when : Goals are chained or bundled ("recommend courses AND
                              build my schedule", "pick electives AND map my degree").
                   Do NOT use if : "after finishing X, what can I take?" — that is a
                              prerequisite-sequence question, not stacked goals → simple_task.

                ════════════════════════════════════════════════════
                EXAMPLES
                ════════════════════════════════════════════════════
                clarify        "What should I take next?"
                clarify        "I am a junior in STAT, recommend me something"  ← no completed courses
                simple_task    "Which STAT courses are low difficulty?"
                simple_task    "What do people say about Professor Smith on Reddit?"
                build_single_plan  "I am a junior in STAT, done STAT 200 + STAT 400, recommend next semester courses"
                planner        "Recommend me courses, then build me a schedule"

                ════════════════════════════════════════════════════
                """;
        return rules + "QUERY\n\"" + userInput + "\"";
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
