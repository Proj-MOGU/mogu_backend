package com.mogu.chat.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_room_member")
public class ChatRoomMemberJpaEntity {
    @Id
    UUID id;

    @Column(name = "room_id", nullable = false)
    UUID roomId;

    @Column(name = "member_id", nullable = false)
    UUID memberId;

    @Column(name = "first_visible_seq", nullable = false)
    long firstVisibleSeq;

    @Column(name = "joined_at", nullable = false)
    Instant joinedAt;

    @Column(name = "left_at")
    Instant leftAt;

    protected ChatRoomMemberJpaEntity() {}
}
