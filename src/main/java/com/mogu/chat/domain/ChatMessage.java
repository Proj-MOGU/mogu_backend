package com.mogu.chat.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

public record ChatMessage(
        UUID id,
        UUID roomId,
        long seq,
        MemberId senderId,
        ChatMessageType type,
        String content,
        UUID clientMessageKey,
        Instant sentAt,
        boolean hiddenForAll) {
    public static ChatMessage text(UUID roomId, long seq, MemberId senderId, String content, UUID key, Instant now) {
        Objects.requireNonNull(senderId);
        Objects.requireNonNull(key);
        if (content == null || content.isBlank() || content.length() > 1000) {
            throw new IllegalArgumentException("Text must contain between 1 and 1000 characters");
        }
        return new ChatMessage(
                UUID.randomUUID(),
                roomId,
                seq,
                senderId,
                ChatMessageType.TEXT,
                content,
                key,
                now.truncatedTo(ChronoUnit.MICROS),
                false);
    }
}
