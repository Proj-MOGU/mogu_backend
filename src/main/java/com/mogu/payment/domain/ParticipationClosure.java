package com.mogu.payment.domain;

import com.mogu.common.groupbuy.GroupId;
import java.time.Instant;
import java.util.UUID;

public record ParticipationClosure(
        ParticipationId participationId,
        GroupId groupId,
        ParticipationClosureReason reason,
        UUID sourceEventId,
        Instant occurredAt) {
    public ParticipationClosure {
        if (participationId == null || groupId == null || reason == null || sourceEventId == null || occurredAt == null)
            throw new IllegalArgumentException("closure fields are required");
    }
}
