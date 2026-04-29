package com.college_advisor.eval.listener;

/**
 * Immutable snapshot of a single LLM call.
 * No dependency on Braintrust or graph code.
 */
public record LlmCallEvent(
        String modelName,
        int    promptTokens,
        int    completionTokens,
        int    totalTokens,
        long   latencyMs
) {}
