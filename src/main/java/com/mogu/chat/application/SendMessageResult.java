package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessage;

public record SendMessageResult(ChatMessage message, boolean created) {}
