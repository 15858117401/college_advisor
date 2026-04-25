package com.college_advisor.service.agent;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;

/**
 * 独立可复用的 ReAct agent。
 * 内部由 langchain4j AiServices 驱动工具调用循环，不依赖任何 graph state。
 */
public class ReactAgent {

    private static final int DEFAULT_MAX_TOOL_CALLS = 8;

    /**
     * 行为规范 prompt，所有调用方共享。只描述工具使用规则，不涉及任何业务领域。
     * 调用方通过构造器注入自己的领域 prompt。
     */
    static final String BASE_SYSTEM_PROMPT = """
            You have access to a set of tools. Use them to retrieve accurate information before answering.
            Call tools when needed. Do not guess or fabricate information.
            If no tool can answer the question, say so clearly.
            """;

    private final CollegeAdvisorAgent agent;

    /**
     * @param model  langchain4j ChatModel (e.g. GoogleAiGeminiChatModel)
     * @param tools  @Tool-annotated tool objects (e.g. CourseDataTools, CourseSectionTools, …)
     */
    public ReactAgent(ChatModel model, Object... tools) {
        this(model, null, tools);
    }

    /**
     * @param model            langchain4j ChatModel
     * @param additionalPrompt extra domain prompt appended to BASE_SYSTEM_PROMPT; null for none
     * @param tools            @Tool-annotated tool objects
     */
    public ReactAgent(ChatModel model, String additionalPrompt, Object... tools) {
        String systemPrompt = (additionalPrompt == null || additionalPrompt.isBlank())
                ? BASE_SYSTEM_PROMPT
                : BASE_SYSTEM_PROMPT + "\n" + additionalPrompt;

        this.agent = AiServices.builder(CollegeAdvisorAgent.class)
                .chatModel(model)
                .tools(tools)
                .systemMessageProvider(id -> systemPrompt)
                .maxSequentialToolsInvocations(DEFAULT_MAX_TOOL_CALLS)
                .build();
    }

    /**
     * 执行一次完整的 ReAct 循环（langchain4j 内部管理工具调用）。
     * 超出工具调用上限或发生错误时返回友好的 fallback 消息。
     */
    public String run(String userInput) {
        try {
            return agent.chat(userInput);
        } catch (Exception e) {
            System.out.println("[ReactAgent] tool call limit exceeded or error, returning fallback: " + e.getMessage());
            return "抱歉，处理您的请求时超出了工具调用上限，请尝试更简单的问题。";
        }
    }
}
