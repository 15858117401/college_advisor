package com.college_advisor.service.conversation;

import com.college_advisor.service.graph.state.MainState;
import org.bsc.langgraph4j.CompiledGraph;

import java.util.List;
import java.util.Map;

public class ConversationService {

    private final CompiledGraph<MainState> graph;
    private final ConversationStore store;

    public ConversationService(CompiledGraph<MainState> graph, ConversationStore store) {
        this.graph = graph;
        this.store = store;
    }

    public String createConversation(String userId) {
        return store.createConversation(userId);
    }

    public String chat(String userId, String conversationId, String userInput) throws Exception {
        List<ConversationMessage> history = store.loadHistory(conversationId);

        MainState result = graph.invoke(Map.of(
                "userInput",           userInput,
                "userId",              userId,
                "conversationId",      conversationId,
                "conversationHistory", history
        )).get();

        String response = result.response();

        store.appendMessage(conversationId, "user",      userInput);
        store.appendMessage(conversationId, "assistant", response);

        return response;
    }
}
