package com.college_advisor.service.graph.state;

import java.io.Serializable;

/**
 * Gemini 对话中一个 part（text / thought / function_call / function_response）。
 * 一条 ConversationMessage 可包含多个 Part（如 thought + function_call 同时出现）。
 */
public record Part(
    String type,     // "text" | "thought" | "function_call" | "function_response"
    String name,     // tool name，仅 function_call / function_response 时有值，其余为 null
    String content   // 文本内容 / JSON args / JSON 结果
) implements Serializable {

    /** 便捷工厂：文字消息 */
    public static Part text(String content) {
        return new Part("text", null, content);
    }

    /** 便捷工厂：推理过程（Gemini thought） */
    public static Part thought(String content) {
        return new Part("thought", null, content);
    }

    /** 便捷工厂：function call */
    public static Part functionCall(String name, String argsJson) {
        return new Part("function_call", name, argsJson);
    }

    /** 便捷工厂：function response */
    public static Part functionResponse(String name, String resultJson) {
        return new Part("function_response", name, resultJson);
    }
}
