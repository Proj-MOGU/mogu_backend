package com.mogu.chat.infrastructure;

import com.mogu.chat.domain.ChatMessageReportStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_message_report")
public class ChatMessageReportJpaEntity {
    @Id
    UUID id;

    @Column(name = "report_id", nullable = false, unique = true)
    UUID reportId;

    @Column(name = "message_id", nullable = false)
    UUID messageId;

    @Column(name = "reporter_id", nullable = false)
    UUID reporterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    ChatMessageReportStatus status;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    protected ChatMessageReportJpaEntity() {}
}
