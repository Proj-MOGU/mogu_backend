package com.mogu.report.domain;

import com.mogu.common.auth.OperatorId;
import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class ReportDecision {
    private final UUID id;
    private final UUID reportId;
    private final ReportDecisionResult result;
    private final UUID dispositionId;
    private final OperatorId operatorId;
    private final String reason;
    private final Instant decidedAt;

    private ReportDecision(
            UUID id,
            UUID reportId,
            ReportDecisionResult result,
            UUID dispositionId,
            OperatorId operatorId,
            String reason,
            Instant decidedAt) {
        this.id = id;
        this.reportId = reportId;
        this.result = result;
        this.dispositionId = dispositionId;
        this.operatorId = operatorId;
        this.reason = reason;
        this.decidedAt = decidedAt == null ? null : decidedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public static ReportDecision reconstitute(
            UUID id,
            UUID reportId,
            ReportDecisionResult result,
            UUID dispositionId,
            OperatorId operatorId,
            String reason,
            Instant decidedAt) {
        return new ReportDecision(id, reportId, result, dispositionId, operatorId, reason, decidedAt);
    }

    public UUID id() {
        return id;
    }

    public UUID reportId() {
        return reportId;
    }

    public ReportDecisionResult result() {
        return result;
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

    public Instant decidedAt() {
        return decidedAt;
    }

    public static ReportDecision dismiss(UUID reportId, OperatorId operatorId, String reason, Instant now) {
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new BusinessException(ReportErrorCode.REPORT_INVALID_REASON);
        if (reportId == null || operatorId == null || now == null)
            throw new BusinessException(ReportErrorCode.REPORT_INVALID_INPUT);
        return new ReportDecision(
                UUID.randomUUID(), reportId, ReportDecisionResult.DISMISSED, null, operatorId, reason, now);
    }

    public static ReportDecision uphold(
            UUID reportId, UUID dispositionId, OperatorId operatorId, String reason, Instant now) {
        if (reportId == null
                || dispositionId == null
                || operatorId == null
                || reason == null
                || reason.isBlank()
                || reason.length() > 1000
                || now == null) throw new BusinessException(ReportErrorCode.REPORT_INVALID_INPUT);
        return new ReportDecision(
                UUID.randomUUID(), reportId, ReportDecisionResult.UPHELD, dispositionId, operatorId, reason, now);
    }
}
