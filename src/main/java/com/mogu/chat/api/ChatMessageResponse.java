package com.mogu.chat.api;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record ChatMessageResponse(
        @Schema(description = "메시지 식별자", example = "00000000-0000-4000-8000-000000000041")
        UUID messageId,

        @Schema(description = "방 안의 메시지 순서 번호", example = "1")
        long seq,

        @Schema(
                description = "보낸 회원 식별자. 시스템 메시지는 null",
                example = "00000000-0000-4000-8000-000000000001",
                nullable = true)
        UUID senderId,

        @Schema(description = "메시지 종류", example = "TEXT") ChatMessageType type,
        @Schema(description = "메시지 내용", example = "안녕하세요.") String content,

        @Schema(description = "메시지를 저장한 시각", example = "2026-12-01T07:00:00.123456Z")
        Instant sentAt) {
    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(
                message.id(),
                message.seq(),
                message.senderId() == null ? null : message.senderId().value(),
                message.type(),
                message.content(),
                message.sentAt());
    }
}
