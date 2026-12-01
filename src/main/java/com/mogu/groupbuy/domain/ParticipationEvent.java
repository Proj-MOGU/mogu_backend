package com.mogu.groupbuy.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ParticipationEvent(
        UUID id,
        UUID participationId,
        GroupId groupId,
        MemberId memberId,
        ParticipationEventType type,
        ParticipationStatus fromStatus,
        ParticipationStatus toStatus,
        PaymentState fromPaymentState,
        PaymentState toPaymentState,
        Instant occurredAt,
        Instant recordedAt,
        ActorType actorType,
        UUID actorId,
        PostId postId,
        UUID dispositionId,
        List<UUID> reportIds,
        UUID paymentId,
        UUID causeEventId,
        String reasonCode,
        String reasonDetail) {
    public ParticipationEvent {
        Objects.requireNonNull(id);
        Objects.requireNonNull(participationId);
        Objects.requireNonNull(groupId);
        Objects.requireNonNull(memberId);
        Objects.requireNonNull(type);
        Objects.requireNonNull(toStatus);
        Objects.requireNonNull(toPaymentState);
        Objects.requireNonNull(actorType);
        occurredAt = Objects.requireNonNull(occurredAt).truncatedTo(ChronoUnit.MICROS);
        recordedAt = Objects.requireNonNull(recordedAt).truncatedTo(ChronoUnit.MICROS);
        reportIds = List.copyOf(reportIds);
    }
}
