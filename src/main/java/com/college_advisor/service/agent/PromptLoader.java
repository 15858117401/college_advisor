package com.college_advisor.service.agent;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Loads agent system prompts from classpath resources under prompts/{agentName}.txt.
 * Usage: PromptLoader.load("recommender")
 */
public class PromptLoader {

    private PromptLoader() {}

    public static String load(String agentName) {
        String path = "prompts/" + agentName + ".txt";
        try (InputStream in = PromptLoader.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("Prompt file not found on classpath: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load prompt: " + path, e);
        }
    }
}
