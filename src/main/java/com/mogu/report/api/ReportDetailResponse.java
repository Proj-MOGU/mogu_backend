package com.mogu.report.api;

import com.mogu.report.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record ReportDetailResponse(
        @Schema(description = "신고 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID reportId,

        @Schema(description = "신고자 회원 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID reporterId,

        @Schema(description = "신고 대상 종류") ReportTargetType targetType,

        @Schema(description = "신고 대상 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID targetId,

        @Schema(description = "피신고자 회원 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID reportedMemberId,

        @Schema(description = "신고 사유 코드") ReasonCode reasonCode,
        @Schema(description = "상세 사유") String detail,
        @Schema(description = "저장된 신고 증거 문자열") String evidenceSnapshot,

        @Schema(description = "신고 접수 시각", example = "2026-12-01T12:00:00Z")
        Instant reportedAt,

        @Schema(description = "판단 상태") ReportStatus status,
        @Schema(description = "판단 정보. 처리 중이면 null") ReportDecisionResponse decision) {
    public static ReportDetailResponse from(ReportDetail value) {
        return new ReportDetailResponse(
                value.reportId(),
                value.reporterId(),
                value.targetType(),
                value.targetId(),
                value.reportedMemberId(),
                value.reasonCode(),
                value.detail(),
                value.evidenceSnapshot(),
                value.reportedAt(),
                value.status(),
                value.decision() == null ? null : ReportDecisionResponse.from(value.decision()));
    }
}
