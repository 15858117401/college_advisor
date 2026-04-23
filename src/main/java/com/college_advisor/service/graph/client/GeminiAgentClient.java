package com.college_advisor.service.graph.client;

import com.college_advisor.service.agent.ConversationMessage;
import com.college_advisor.service.agent.Part;
import com.college_advisor.service.tools.ToolRegistry;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class GeminiAgentClient {

    private static final String ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";

    private final String apiKey;
    private final String modelName;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public GeminiAgentClient(String apiKey, String modelName) {
        this.apiKey     = apiKey;
        this.modelName  = modelName;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.mapper = new ObjectMapper();
    }

    /**
     * Sends a multi-turn conversation to Gemini with optional tool declarations.
     *
     * @param messages ordered conversation history
     * @param tools    list of tools to expose; may be empty or null
     * @return parsed response containing text and/or function call parts
     */
    public GeminiAgentResponse chat(List<ConversationMessage> messages, List<ToolRegistry.Tool> tools)
            throws Exception {
        return chat(messages, tools, null);
    }

    public GeminiAgentResponse chat(List<ConversationMessage> messages, List<ToolRegistry.Tool> tools,
                                    String systemInstruction) throws Exception {

        int toolCount = (tools == null) ? 0 : tools.size();
        System.out.println("[agent] calling Gemini with " + messages.size()
                + " messages, " + toolCount + " tools");

        String url  = String.format(ENDPOINT_TEMPLATE, modelName, apiKey);
        String body = buildRequestBody(messages, tools, systemInstruction);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(60))
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new RuntimeException("Gemini agent call failed: "
                    + response.statusCode() + " " + response.body());
        }

        return parseResponse(response.body());
    }

    // -------------------------------------------------------------------------
    // Request building
    // -------------------------------------------------------------------------

    private String buildRequestBody(List<ConversationMessage> messages, List<ToolRegistry.Tool> tools,
                                    String systemInstruction) throws Exception {

        ObjectNode root = mapper.createObjectNode();

        // systemInstruction (optional)
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            ObjectNode sysNode  = mapper.createObjectNode();
            ObjectNode sysPart  = mapper.createObjectNode();
            ArrayNode  sysParts = mapper.createArrayNode();
            sysPart.put("text", systemInstruction);
            sysParts.add(sysPart);
            sysNode.set("parts", sysParts);
            root.set("systemInstruction", sysNode);
        }

        // contents
        ArrayNode contents = mapper.createArrayNode();
        for (ConversationMessage msg : messages) {
            ObjectNode contentNode = mapper.createObjectNode();
            contentNode.put("role", msg.role());

            ArrayNode partsNode = mapper.createArrayNode();
            for (Part part : msg.parts()) {
                partsNode.add(convertPartToJson(part));
            }
            contentNode.set("parts", partsNode);
            contents.add(contentNode);
        }
        root.set("contents", contents);

        // tools (omit entirely when list is empty)
        if (tools != null && !tools.isEmpty()) {
            ArrayNode toolsArray   = mapper.createArrayNode();
            ObjectNode toolWrapper = mapper.createObjectNode();
            ArrayNode funcDecls    = mapper.createArrayNode();

            for (ToolRegistry.Tool tool : tools) {
                ObjectNode decl = mapper.createObjectNode();
                decl.put("name", tool.name());
                decl.put("description", tool.description());
                // parametersSchema() returns a Map<String,Object>; convert via ObjectMapper
                JsonNode schemaNode = mapper.valueToTree(tool.parametersSchema());
                decl.set("parameters", schemaNode);
                funcDecls.add(decl);
            }

            toolWrapper.set("functionDeclarations", funcDecls);
            toolsArray.add(toolWrapper);
            root.set("tools", toolsArray);
        }

        // generationConfig
        ObjectNode genConfig = mapper.createObjectNode();
        genConfig.put("temperature", 0.2);
        root.set("generationConfig", genConfig);

        return mapper.writeValueAsString(root);
    }

    /** Converts a {@link Part} to its Gemini JSON representation. */
    private ObjectNode convertPartToJson(Part part) throws Exception {
        ObjectNode node = mapper.createObjectNode();
        switch (part.type()) {
            case "text" -> node.put("text", part.content());
            case "thought" -> {
                node.put("thought", true);
                node.put("text", part.content());
            }
            case "function_call" -> {
                ObjectNode fc = mapper.createObjectNode();
                fc.put("name", part.name());
                // content is a JSON string representing args
                JsonNode argsNode = mapper.readTree(part.content());
                fc.set("args", argsNode);
                node.set("functionCall", fc);
            }
            case "function_response" -> {
                ObjectNode fr = mapper.createObjectNode();
                fr.put("name", part.name());
                ObjectNode responseWrapper = mapper.createObjectNode();
                responseWrapper.put("result", part.content());
                fr.set("response", responseWrapper);
                node.set("functionResponse", fr);
            }
            default -> node.put("text", part.content()); // fallback
        }
        return node;
    }

    // -------------------------------------------------------------------------
    // Response parsing
    // -------------------------------------------------------------------------

    private GeminiAgentResponse parseResponse(String responseBody) throws Exception {
        JsonNode root = mapper.readTree(responseBody);
        JsonNode partsNode = root
                .path("candidates").get(0)
                .path("content")
                .path("parts");

        List<Part> parts = new ArrayList<>();

        if (partsNode.isArray()) {
            for (JsonNode p : partsNode) {
                Part parsed = parsePartNode(p);
                if (parsed != null) {
                    parts.add(parsed);
                }
            }
        }

        return new GeminiAgentResponse(parts);
    }

    private Part parsePartNode(JsonNode p) throws Exception {
        // thought: has "thought": true + "text"
        if (p.has("thought") && p.get("thought").asBoolean(false) && p.has("text")) {
            return Part.thought(p.get("text").asText(""));
        }

        // functionCall
        if (p.has("functionCall")) {
            JsonNode fc   = p.get("functionCall");
            String   name = fc.path("name").asText("");
            String   args = mapper.writeValueAsString(fc.path("args"));
            return Part.functionCall(name, args);
        }

        // plain text
        if (p.has("text")) {
            return Part.text(p.get("text").asText(""));
        }

        // unknown part shape — skip
        return null;
    }
}
