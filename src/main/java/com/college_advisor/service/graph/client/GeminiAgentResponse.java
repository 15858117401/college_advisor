package com.college_advisor.service.graph.client;

import com.college_advisor.service.graph.state.Part;

import java.util.List;

public record GeminiAgentResponse(List<Part> parts) {

    public boolean hasText() {
        return parts.stream().anyMatch(p -> "text".equals(p.type()));
    }

    public boolean hasFunctionCall() {
        return parts.stream().anyMatch(p -> "function_call".equals(p.type()));
    }

    public String getText() {
        return parts.stream()
                .filter(p -> "text".equals(p.type()))
                .map(Part::content)
                .findFirst()
                .orElse(null);
    }

    public List<Part> getFunctionCalls() {
        return parts.stream().filter(p -> "function_call".equals(p.type())).toList();
    }
}
