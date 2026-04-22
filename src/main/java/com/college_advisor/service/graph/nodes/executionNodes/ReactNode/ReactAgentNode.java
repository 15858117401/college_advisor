package com.college_advisor.service.graph.nodes.executionNodes.ReactNode;

import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiAgentResponse;
import com.college_advisor.service.graph.state.ConversationMessage;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import com.college_advisor.service.graph.state.ReactContext;
import com.college_advisor.service.graph.state.ReactRound;
import com.college_advisor.service.tools.ToolRegistry;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.Map;

public class ReactAgentNode implements NodeAction<MainState> {

    private static final int MAX_TOOL_CALLS = 8;

    private final GeminiAgentClient agentClient;
    private final ToolRegistry toolRegistry;

    /** 生产构造器 */
    public ReactAgentNode(GeminiAgentClient agentClient, ToolRegistry toolRegistry) {
        this.agentClient  = agentClient;
        this.toolRegistry = toolRegistry;
    }

    /** 骨架 / 测试用无参构造器 */
    public ReactAgentNode() {
        this(null, null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[react_agent] executing");

        // ── 骨架模式（无 agentClient）──────────────────────────────────
        if (agentClient == null) {
            return Map.of(
                "response",     "stub: react_agent 回复",
                "nodeHistory",  "react_agent"
            );
        }

        // ── 生产模式 ────────────────────────────────────────────────────
        ReactContext ctx = state.reactContext();

        // 情况 A：首次进入
        if (ctx.rounds().isEmpty()) {
            ReactRound newRound = new ReactRound();
            newRound = newRound.appendMessage(ConversationMessage.user(state.userInput()));
            ctx = ctx.addRound(newRound);
        }
        // 情况 B：上一个 round 失败，重试进来
        else if ("failed".equals(ctx.currentRound().status())) {
            String errorMessage = state.currentError() != null
                    ? state.currentError().message : "unknown error";

            // 取上一个 round 最后一次 function_call 的 tool 名
            String toolName = "unknown";
            var lastCallParts = ctx.currentRound().lastFunctionCallParts();
            if (!lastCallParts.isEmpty()) {
                toolName = lastCallParts.get(0).name();
            }

            String retryMsg = "用户问：" + state.userInput() + "\n"
                    + "注意：上次工具调用 [" + toolName + "] 执行失败（" + errorMessage + "），请换一种方式回答。";

            ReactRound newRound = new ReactRound();
            newRound = newRound.appendMessage(ConversationMessage.user(retryMsg));
            ctx = ctx.addRound(newRound);
        }
        // 情况 C：正常 tool loop 回来，继续当前 round
        // (else: do nothing — use existing current round)

        ReactRound currentRound = ctx.currentRound();

        // 超出 tool call 上限，直接返回 fallback，不调 Gemini
        if (ctx.totalToolCalls() > MAX_TOOL_CALLS) {
            System.out.println("[react_agent] tool call limit exceeded, returning fallback");
            currentRound = currentRound.withStatus("success");
            ctx = ctx.updateCurrentRound(currentRound);
            return Map.of(
                "reactContext", ctx,
                "response",     "抱歉，处理您的请求时超出了工具调用上限，请尝试更简单的问题。",
                "nodeHistory",  "react_agent"
            );
        }

        // 调用 Gemini
        GeminiAgentResponse response = agentClient.chat(currentRound.messages(), toolRegistry.all());

        if (response.hasText()) {
            // 得到文本回复，标记 round 成功
            currentRound = currentRound.withStatus("success");
            ctx = ctx.updateCurrentRound(currentRound);
            return Map.of(
                "reactContext", ctx,
                "response",     response.getText(),
                "nodeHistory",  "react_agent"
            );
        } else {
            // 含 function_call，追加 model 消息，继续 tool loop
            ConversationMessage modelMsg = ConversationMessage.model(response.parts());
            currentRound = currentRound.appendMessage(modelMsg);
            ctx = ctx.updateCurrentRound(currentRound);
            return Map.of(
                "reactContext", ctx,
                "nodeHistory",  "react_agent"
            );
        }
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";

        // 骨架模式：没有 agentClient，response 已经写了，直接 output
        if (agentClient == null) return "output";

        ReactContext ctx = state.reactContext();
        ReactRound current = ctx.currentRound();

        // round 已成功完成（apply 里标了 success），直接输出
        if (current == null || "success".equals(current.status())) {
            return "output";
        }

        // round 仍 active：有待执行的 function_call → react_tools
        if (!current.lastFunctionCallParts().isEmpty()) {
            return "react_tools";
        }
        return "output";
    }
}
