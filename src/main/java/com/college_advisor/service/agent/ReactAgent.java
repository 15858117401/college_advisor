package com.college_advisor.service.agent;

import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiAgentResponse;
import com.college_advisor.service.agent.ConversationMessage;
import com.college_advisor.service.agent.Part;
import com.college_advisor.service.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 独立可复用的 ReAct agent。
 * 内部管理对话历史和 tool 执行循环，不依赖任何 graph state。
 * 父图的 SimpleTaskNode 和 execution_subgraph 里的 sub-agents 都可以调用。
 */
public class ReactAgent {

    private static final int MAX_TOOL_CALLS = 8;

    /**
     * 行为规范 prompt，所有调用方共享。只描述工具使用规则，不涉及任何业务领域。
     * 调用方通过 run(userInput, tools, callerPrompt) 注入自己的领域 prompt。
     */
    static final String BASE_SYSTEM_PROMPT = """
            You have access to a set of tools. Use them to retrieve accurate information before answering.
            Call tools when needed. Do not guess or fabricate information.
            If no tool can answer the question, say so clearly.
            """;

    private final GeminiAgentClient agentClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public ReactAgent(GeminiAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    /**
     * 执行一次完整的 ReAct 循环（仅用通用 prompt）。
     */
    public String run(String userInput, List<ToolRegistry.Tool> tools) throws Exception {
        return run(userInput, tools, null);
    }

    /**
     * 执行一次完整的 ReAct 循环。
     *
     * @param userInput        用户输入
     * @param tools            可用工具列表
     * @param additionalPrompt 调用方追加的 prompt；null 时只用 BASE_SYSTEM_PROMPT
     * @return 最终文本回复
     */
    public String run(String userInput, List<ToolRegistry.Tool> tools, String additionalPrompt)
            throws Exception {

        String systemPrompt = buildSystemPrompt(additionalPrompt);

        List<ConversationMessage> messages = new ArrayList<>();
        messages.add(ConversationMessage.user(userInput));
        int toolCallCount = 0;

        while (toolCallCount <= MAX_TOOL_CALLS) {
            GeminiAgentResponse response = agentClient.chat(messages, tools, systemPrompt);

            if (response.hasText()) {
                return response.getText();
            }

            // 追加 model 消息（含 function_call parts）
            messages.add(ConversationMessage.model(response.parts()));

            // 执行所有 function_call，收集结果
            List<Part> responseParts = new ArrayList<>();
            for (Part callPart : response.getFunctionCalls()) {
                try {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> args = mapper.readValue(callPart.content(), Map.class);
                    String result = findTool(tools, callPart.name()).execute(args);
                    responseParts.add(Part.functionResponse(callPart.name(), result));
                    System.out.println("[simple_task] executed: " + callPart.name());
                } catch (Exception e) {
                    throw new RuntimeException(
                            "Tool execution failed [" + callPart.name() + "]: " + e.getMessage(), e);
                }
                toolCallCount++;
            }

            messages.add(ConversationMessage.userWithParts(responseParts));
        }

        System.out.println("[simple_task] tool call limit exceeded, returning fallback");
        return "抱歉，处理您的请求时超出了工具调用上限，请尝试更简单的问题。";
    }

    private String buildSystemPrompt(String additionalPrompt) {
        if (additionalPrompt == null || additionalPrompt.isBlank()) return BASE_SYSTEM_PROMPT;
        return BASE_SYSTEM_PROMPT + "\n" + additionalPrompt;
    }

    private ToolRegistry.Tool findTool(List<ToolRegistry.Tool> tools, String name) {
        return tools.stream()
                .filter(t -> t.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown tool: " + name));
    }
}
