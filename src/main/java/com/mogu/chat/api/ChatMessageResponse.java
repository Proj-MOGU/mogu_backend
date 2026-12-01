package com.mogu.chat.api;

import com.mogu.chat.application.ChatMessageResult;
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

        @Schema(description = "메시지 내용. 숨김 상태이면 신고된 메시지입니다 안내 문구를 반환합니다", example = "안녕하세요.")
        String content,

        @Schema(description = "메시지를 저장한 시각", example = "2026-12-01T07:00:00.123456Z")
        Instant sentAt,

        @Schema(description = "조회 회원에게 숨겨진 메시지인지 여부", example = "false")
        boolean hidden) {
    public static ChatMessageResponse from(ChatMessageResult message) {
        return new ChatMessageResponse(
                message.id(),
                message.seq(),
                message.senderId() == null ? null : message.senderId().value(),
                message.type(),
                message.content(),
                message.sentAt(),
                message.hidden());
    }
}
