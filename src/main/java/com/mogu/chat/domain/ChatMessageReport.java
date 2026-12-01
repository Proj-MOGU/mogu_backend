package com.mogu.chat.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

public record ChatMessageReport(
        UUID id,
        UUID reportId,
        UUID messageId,
        MemberId reporterId,
        ChatMessageReportStatus status,
        Instant createdAt,
        Instant updatedAt) {
    public static ChatMessageReport create(
            UUID reportId, UUID messageId, MemberId reporterId, ChatMessageReportStatus status, Instant now) {
        Instant time = now.truncatedTo(ChronoUnit.MICROS);
        return new ChatMessageReport(UUID.randomUUID(), reportId, messageId, reporterId, status, time, time);
    }

    public ChatMessageReport transitionTo(ChatMessageReportStatus next, Instant now) {
        if (status != ChatMessageReportStatus.REPORTED || next == ChatMessageReportStatus.REPORTED) return this;
        return new ChatMessageReport(
                id, reportId, messageId, reporterId, next, createdAt, now.truncatedTo(ChronoUnit.MICROS));
    }

    public static boolean isHiddenForAll(List<ChatMessageReport> reports) {
        return reports.stream().anyMatch(report -> report.status() == ChatMessageReportStatus.UPHELD)
                || reports.stream()
                                .filter(report -> report.status() == ChatMessageReportStatus.REPORTED)
                                .map(ChatMessageReport::reporterId)
                                .distinct()
                                .count()
                        >= 2;
    }
}
