package com.college_advisor.service.conversation;

import java.util.List;

public interface ConversationStore {
    String createConversation(String userId);
    void appendMessage(String conversationId, String role, String content);
    List<ConversationMessage> loadHistory(String conversationId);
}
