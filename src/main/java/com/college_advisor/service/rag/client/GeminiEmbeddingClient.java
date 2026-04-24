package com.college_advisor.service.rag.client;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.googleai.GoogleAiEmbeddingModel;

/**
 * Wraps langchain4j {@code GoogleAiEmbeddingModel} to expose a simple {@code float[]} API.
 */
public class GeminiEmbeddingClient {

    private final GoogleAiEmbeddingModel embeddingModel;

    public GeminiEmbeddingClient(String apiKey, String embeddingModelName, int outputDimensionality) {
        this.embeddingModel = GoogleAiEmbeddingModel.builder()
                .apiKey(apiKey)
                .modelName(embeddingModelName)
                .outputDimensionality(outputDimensionality)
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
            Embedding embedding = embeddingModel.embed(text).content();
            return embedding.vector();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Gemini embed failed: " + e.getMessage(), e);
        }
    }
}
