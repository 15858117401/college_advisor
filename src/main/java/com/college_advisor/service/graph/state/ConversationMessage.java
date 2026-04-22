package com.college_advisor.service.graph.state;

import java.io.Serializable;
import java.util.List;

/**
 * 对应 Gemini API 里一个 "content" 回合（role + parts）。
 * role="user"  → 用户输入 或 tool 结果
 * role="model" → Gemini 回复（可含 thought、function_call、text）
 */
public record ConversationMessage(
    String role,        // "user" | "model"
    List<Part> parts
) implements Serializable {

    public static ConversationMessage user(String text) {
        return new ConversationMessage("user", List.of(Part.text(text)));
    }

    public static ConversationMessage userWithParts(List<Part> parts) {
        return new ConversationMessage("user", parts);
    }

    public static ConversationMessage model(List<Part> parts) {
        return new ConversationMessage("model", parts);
    }

    /** 是否含有 function_call part */
    public boolean hasFunctionCall() {
        return parts.stream().anyMatch(p -> "function_call".equals(p.type()));
    }

    /** 取所有 function_call parts */
    public List<Part> getFunctionCallParts() {
        return parts.stream().filter(p -> "function_call".equals(p.type())).toList();
    }

    /** 取第一个 text part 的内容，没有则返回 null */
    public String getTextContent() {
        return parts.stream()
                .filter(p -> "text".equals(p.type()))
                .map(Part::content)
                .findFirst()
                .orElse(null);
    }
}
