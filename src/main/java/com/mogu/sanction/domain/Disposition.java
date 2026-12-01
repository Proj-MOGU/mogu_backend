package com.mogu.sanction.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.error.BusinessException;
import com.mogu.report.domain.ReasonCode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

public final class Disposition {
    private final UUID id;
    private final MemberId memberId;
    private final DispositionType type;
    private final Integer durationDays;
    private final Instant startsAt;
    private final Instant endsAt;
    private final ReasonCode reasonCode;
    private final String detail;
    private final OperatorId operatorId;
    private final Instant decidedAt;
    private final List<UUID> reportIds;

    private Disposition(
            UUID id,
            MemberId memberId,
            DispositionType type,
            Integer durationDays,
            Instant startsAt,
            Instant endsAt,
            ReasonCode reasonCode,
            String detail,
            OperatorId operatorId,
            Instant decidedAt,
            List<UUID> reportIds) {
        this.id = id;
        this.memberId = memberId;
        this.type = type;
        this.durationDays = durationDays;
        this.startsAt = startsAt == null ? null : startsAt.truncatedTo(ChronoUnit.MICROS);
        this.endsAt = endsAt == null ? null : endsAt.truncatedTo(ChronoUnit.MICROS);
        this.reasonCode = reasonCode;
        this.detail = detail;
        this.operatorId = operatorId;
        this.decidedAt = decidedAt == null ? null : decidedAt.truncatedTo(ChronoUnit.MICROS);
        this.reportIds = List.copyOf(reportIds);
    }

    public static Disposition reconstitute(
            UUID id,
            MemberId memberId,
            DispositionType type,
            Integer durationDays,
            Instant startsAt,
            Instant endsAt,
            ReasonCode reasonCode,
            String detail,
            OperatorId operatorId,
            Instant decidedAt,
            List<UUID> reportIds) {
        return new Disposition(
                id,
                memberId,
                type,
                durationDays,
                startsAt,
                endsAt,
                reasonCode,
                detail,
                operatorId,
                decidedAt,
                reportIds);
    }

    public UUID id() {
        return id;
    }

    public MemberId memberId() {
        return memberId;
    }

    public DispositionType type() {
        return type;
    }

    public Integer durationDays() {
        return durationDays;
    }

    public Instant startsAt() {
        return startsAt;
    }

    public Instant endsAt() {
        return endsAt;
    }

    public ReasonCode reasonCode() {
        return reasonCode;
    }

    public String detail() {
        return detail;
    }

    public OperatorId operatorId() {
        return operatorId;
    }

    public Instant decidedAt() {
        return decidedAt;
    }

    public List<UUID> reportIds() {
        return reportIds;
    }

    public static Disposition create(
            MemberId memberId,
            DispositionType type,
            Integer durationDays,
            ReasonCode reasonCode,
            String detail,
            OperatorId operatorId,
            Instant now,
            List<UUID> reportIds) {
        SanctionRules.duration(type, durationDays);
        SanctionRules.reports(reportIds);
        SanctionRules.reason(detail);
        if (reasonCode == null) throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_REASON);
        if (memberId == null || operatorId == null || now == null)
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
        Instant start = now.truncatedTo(ChronoUnit.MICROS);
        return new Disposition(
                UUID.randomUUID(),
                memberId,
                type,
                durationDays,
                start,
                type == DispositionType.SUSPENSION ? start.plus(durationDays, ChronoUnit.DAYS) : null,
                reasonCode,
                detail,
                operatorId,
                start,
                reportIds);
    }

    public void requireLiftable(Instant now) {
        if (type == DispositionType.WARNING
                || (type == DispositionType.SUSPENSION && !endsAt.isAfter(now.truncatedTo(ChronoUnit.MICROS))))
            throw new BusinessException(SanctionErrorCode.SANCTION_NOT_LIFTABLE);
    }
}
