package com.college_advisor.service.graph.state;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * React 循环中的一次完整尝试。
 * 出错后 ErrorHandler 将本 round 标 "failed"，ReactAgentNode 开新 round 重试。
 */
public record ReactRound(
    List<ConversationMessage> messages,
    String status,         // "active" | "success" | "failed"
    String failureReason   // null 除非 failed；从 ErrorContext.currentError.message 复制
) implements Serializable {

    public ReactRound() {
        this(new ArrayList<>(), "active", null);
    }

    /** 返回末尾 model 消息中的所有 function_call parts（用于 ReactToolsNode 取 tool 调用） */
    public List<Part> lastFunctionCallParts() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            ConversationMessage msg = messages.get(i);
            if ("model".equals(msg.role()) && msg.hasFunctionCall()) {
                return msg.getFunctionCallParts();
            }
        }
        return List.of();
    }

    /** 当前 round 总共发起了几次 tool call */
    public int toolCallCount() {
        return messages.stream()
                .filter(m -> "model".equals(m.role()))
                .mapToInt(m -> (int) m.parts().stream()
                        .filter(p -> "function_call".equals(p.type()))
                        .count())
                .sum();
    }

    public ReactRound withStatus(String newStatus) {
        return new ReactRound(messages, newStatus, failureReason);
    }

    public ReactRound withFailureReason(String reason) {
        return new ReactRound(messages, "failed", reason);
    }

    /** 追加一条消息，返回新的 ReactRound */
    public ReactRound appendMessage(ConversationMessage msg) {
        List<ConversationMessage> updated = new ArrayList<>(messages);
        updated.add(msg);
        return new ReactRound(updated, status, failureReason);
    }
}
