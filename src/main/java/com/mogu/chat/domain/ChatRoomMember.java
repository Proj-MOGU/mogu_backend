package com.mogu.chat.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public record ChatRoomMember(
        UUID id, UUID roomId, MemberId memberId, long firstVisibleSeq, Instant joinedAt, Instant leftAt) {
    public static ChatRoomMember join(ChatRoom room, MemberId memberId, Instant now) {
        return new ChatRoomMember(
                UUID.randomUUID(), room.id(), memberId, room.lastSeq(), now.truncatedTo(ChronoUnit.MICROS), null);
    }

    public ChatRoomMember leave(Instant now) {
        if (leftAt != null) return this;
        return new ChatRoomMember(id, roomId, memberId, firstVisibleSeq, joinedAt, now.truncatedTo(ChronoUnit.MICROS));
    }
}
