package com.mogu.chat.api;

import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record ChatRoomResponse(
        @Schema(description = "채팅방 식별자", example = "00000000-0000-4000-8000-000000000039")
        UUID roomId,

        @Schema(description = "공구 그룹 식별자", example = "00000000-0000-4000-8000-000000000040")
        UUID groupId,

        @Schema(description = "채팅방 상태", example = "OPEN") ChatRoomStatus status,

        @Schema(description = "방에 저장된 마지막 메시지 순서 번호", example = "10")
        long lastSeq) {
    public static ChatRoomResponse from(ChatRoom room) {
        return new ChatRoomResponse(room.id(), room.groupId().value(), room.status(), room.lastSeq());
    }
}
