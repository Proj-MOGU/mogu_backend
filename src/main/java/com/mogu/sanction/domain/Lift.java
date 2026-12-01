package com.mogu.sanction.domain;

import com.mogu.common.auth.OperatorId;
import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class Lift {
    private final UUID id;
    private final UUID dispositionId;
    private final OperatorId operatorId;
    private final String reason;
    private final Instant liftedAt;

    private Lift(UUID id, UUID dispositionId, OperatorId operatorId, String reason, Instant liftedAt) {
        this.id = id;
        this.dispositionId = dispositionId;
        this.operatorId = operatorId;
        this.reason = reason;
        this.liftedAt = liftedAt == null ? null : liftedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public static Lift reconstitute(
            UUID id, UUID dispositionId, OperatorId operatorId, String reason, Instant liftedAt) {
        return new Lift(id, dispositionId, operatorId, reason, liftedAt);
    }

    public UUID id() {
        return id;
    }

    public UUID dispositionId() {
        return dispositionId;
    }

    public OperatorId operatorId() {
        return operatorId;
    }

    public String reason() {
        return reason;
    }

    public Instant liftedAt() {
        return liftedAt;
    }

    public static Lift create(UUID dispositionId, OperatorId operatorId, String reason, Instant now) {
        SanctionRules.reason(reason);
        if (dispositionId == null || operatorId == null || now == null)
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
        return new Lift(UUID.randomUUID(), dispositionId, operatorId, reason, now);
    }
}
