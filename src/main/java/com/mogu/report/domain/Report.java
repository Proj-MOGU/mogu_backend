package com.mogu.report.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class Report {
    private final UUID id;
    private final MemberId reporterId;
    private final ReportTargetType targetType;
    private final UUID targetId;
    private final MemberId reportedMemberId;
    private final ReasonCode reasonCode;
    private final String detail;
    private final String evidenceSnapshot;
    private final Instant reportedAt;

    private Report(
            UUID id,
            MemberId reporterId,
            ReportTargetType targetType,
            UUID targetId,
            MemberId reportedMemberId,
            ReasonCode reasonCode,
            String detail,
            String evidenceSnapshot,
            Instant reportedAt) {
        this.id = id;
        this.reporterId = reporterId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reportedMemberId = reportedMemberId;
        this.reasonCode = reasonCode;
        this.detail = detail;
        this.evidenceSnapshot = evidenceSnapshot;
        this.reportedAt = reportedAt == null ? null : reportedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public static Report reconstitute(
            UUID id,
            MemberId reporterId,
            ReportTargetType targetType,
            UUID targetId,
            MemberId reportedMemberId,
            ReasonCode reasonCode,
            String detail,
            String evidenceSnapshot,
            Instant reportedAt) {
        return new Report(
                id,
                reporterId,
                targetType,
                targetId,
                reportedMemberId,
                reasonCode,
                detail,
                evidenceSnapshot,
                reportedAt);
    }

    public UUID id() {
        return id;
    }

    public MemberId reporterId() {
        return reporterId;
    }

    public ReportTargetType targetType() {
        return targetType;
    }

    public UUID targetId() {
        return targetId;
    }

    public MemberId reportedMemberId() {
        return reportedMemberId;
    }

    public ReasonCode reasonCode() {
        return reasonCode;
    }

    public String detail() {
        return detail;
    }

    public String evidenceSnapshot() {
        return evidenceSnapshot;
    }

    public Instant reportedAt() {
        return reportedAt;
    }

    public static Report create(
            MemberId reporterId,
            ReportTargetType targetType,
            UUID targetId,
            MemberId reportedMemberId,
            ReasonCode reasonCode,
            String detail,
            String evidenceSnapshot,
            Instant reportedAt) {
        if (reporterId == null
                || targetType == null
                || targetId == null
                || reportedMemberId == null
                || reasonCode == null
                || evidenceSnapshot == null
                || reportedAt == null) throw new BusinessException(ReportErrorCode.REPORT_INVALID_INPUT);
        if (reporterId.equals(reportedMemberId)) throw new BusinessException(ReportErrorCode.REPORT_SELF_REPORT);
        if ((reasonCode == ReasonCode.OTHER && (detail == null || detail.isBlank()))
                || (detail != null && detail.length() > 1000))
            throw new BusinessException(ReportErrorCode.REPORT_INVALID_DETAIL);
        return new Report(
                UUID.randomUUID(),
                reporterId,
                targetType,
                targetId,
                reportedMemberId,
                reasonCode,
                detail,
                evidenceSnapshot,
                reportedAt);
    }
}
