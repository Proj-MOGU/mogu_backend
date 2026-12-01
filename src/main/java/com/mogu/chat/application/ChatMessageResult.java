package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageType;
import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.UUID;

public record ChatMessageResult(
        UUID id,
        UUID roomId,
        long seq,
        MemberId senderId,
        ChatMessageType type,
        String content,
        UUID clientMessageKey,
        Instant sentAt,
        boolean hidden) {
    public static ChatMessageResult from(ChatMessage message, boolean personallyHidden) {
        boolean hidden = message.hiddenForAll() || personallyHidden;
        return new ChatMessageResult(
                message.id(),
                message.roomId(),
                message.seq(),
                message.senderId(),
                message.type(),
                hidden ? "신고된 메시지입니다" : message.content(),
                message.clientMessageKey(),
                message.sentAt(),
                hidden);
    }
}
