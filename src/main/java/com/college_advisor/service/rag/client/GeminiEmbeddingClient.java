package com.college_advisor.service.rag.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Calls Gemini {@code embedContent} for the configured embedding model (e.g. gemini-embedding-001).
 */
public class GeminiEmbeddingClient {

    private static final String ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:embedContent?key=%s";

    private final String apiKey;
    private final String embeddingModelName;
    private final int outputDimensionality;
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public GeminiEmbeddingClient(String apiKey, String embeddingModelName, int outputDimensionality) {
        this.apiKey = apiKey;
        this.embeddingModelName = embeddingModelName;
        this.outputDimensionality = outputDimensionality;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * @return embedding values, length {@code outputDimensionality}
     */
    public float[] embedText(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("text must not be blank");
        }
        try {
            return callEmbed(text);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Gemini embed failed: " + e.getMessage(), e);
        }
    }

    private float[] callEmbed(String text) throws Exception {
        String url = String.format(ENDPOINT_TEMPLATE, embeddingModelName, apiKey);
        String body = buildRequestBody(text);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(60))
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new RuntimeException(
                    "Gemini embed HTTP " + response.statusCode() + ": " + response.body());
        }
        return parseEmbedding(response.body());
    }

    private String buildRequestBody(String text) throws Exception {
        ObjectNode root = mapper.createObjectNode();
        root.put("model", "models/" + embeddingModelName);

        ObjectNode part = mapper.createObjectNode();
        part.put("text", text);
        ArrayNode parts = mapper.createArrayNode();
        parts.add(part);

        ObjectNode content = mapper.createObjectNode();
        content.set("parts", parts);
        root.set("content", content);
        root.put("outputDimensionality", outputDimensionality);

        return mapper.writeValueAsString(root);
    }

    private float[] parseEmbedding(String responseBody) throws Exception {
        JsonNode root = mapper.readTree(responseBody);
        JsonNode embedding = root.path("embedding");
        JsonNode values = embedding.path("values");
        if (!values.isArray() || values.isEmpty()) {
            throw new RuntimeException("Missing embedding.values in response");
        }
        float[] out = new float[values.size()];
        int i = 0;
        for (JsonNode n : values) {
            out[i++] = (float) n.asDouble();
        }
        if (outputDimensionality > 0 && out.length != outputDimensionality) {
            throw new RuntimeException(
                    "Expected " + outputDimensionality + " dims, got " + out.length);
        }
        return out;
    }
}
