package com.mogu.chat.infrastructure;

import com.mogu.chat.domain.ChatMessageType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_message")
public class ChatMessageJpaEntity {
    @Id
    UUID id;

    @Column(name = "room_id", nullable = false)
    UUID roomId;

    @Column(nullable = false)
    long seq;

    @Column(name = "sender_id")
    UUID senderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    ChatMessageType type;

    @Column(columnDefinition = "text")
    String content;

    @Column(name = "client_message_key")
    UUID clientMessageKey;

    @Column(name = "sent_at", nullable = false)
    Instant sentAt;

    @Column(name = "hidden_for_all", nullable = false)
    boolean hiddenForAll;

    protected ChatMessageJpaEntity() {}
}
