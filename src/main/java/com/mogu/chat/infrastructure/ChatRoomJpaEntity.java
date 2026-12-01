package com.mogu.chat.infrastructure;

import com.mogu.chat.domain.ChatRoomStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_room")
public class ChatRoomJpaEntity {
    @Id
    UUID id;

    @Column(name = "group_id", nullable = false, unique = true)
    UUID groupId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    ChatRoomStatus status;

    @Column(name = "last_seq", nullable = false)
    long lastSeq;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "closed_at")
    Instant closedAt;

    protected ChatRoomJpaEntity() {}
}
