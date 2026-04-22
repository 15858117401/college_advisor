package com.college_advisor.service.graph.nodes.executionNodes.ClarifyNode;

import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.state.ConversationMessage;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.action.NodeAction;

import java.util.List;
import java.util.Map;

public class ClarifyNode implements NodeAction<MainState> {

    private final GeminiAgentClient agentClient;

    public ClarifyNode(GeminiAgentClient agentClient) {
        this.agentClient = agentClient;
    }

    /** 骨架 / 测试用无参构造器 */
    public ClarifyNode() {
        this(null);
    }

    @Override
    public Map<String, Object> apply(MainState state) throws Exception {
        System.out.println("[clarify] executing");

        if (agentClient == null) {
            return Map.of("response", "stub: clarify 回复", "nodeHistory", "clarify");
        }

        String prompt = "The user sent a message that is too vague to answer directly: \""
                + state.userInput() + "\"\n"
                + "Ask them exactly one short clarifying question to understand what they need.\n"
                + "Do not answer the question. Do not explain yourself. Just ask the question.";

        var response = agentClient.chat(
                List.of(ConversationMessage.user(prompt)),
                List.of()
        );

        return Map.of(
                "response",    response.getText(),
                "nodeHistory", "clarify"
        );
    }

    public String route(MainState state) throws Exception {
        if (state.currentError() != null) return "error_handler";
        return "output";
    }
}
