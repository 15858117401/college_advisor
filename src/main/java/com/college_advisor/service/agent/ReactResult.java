package com.college_advisor.service.agent;

/**
 * Result returned by ReactAgent.run().
 * success=true  → content holds the LLM's final answer.
 * success=false → error holds a classified error description; content is null.
 */
public record ReactResult(boolean success, String content, String error) {

    public static ReactResult ok(String content) {
        return new ReactResult(true, content, null);
    }

    public static ReactResult fail(String error) {
        return new ReactResult(false, null, error);
    }
}
