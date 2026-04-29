package com.college_advisor.service.conversation;

import java.io.Serializable;

public record ConversationMessage(String role, String content, int turnIndex)
        implements Serializable {}
