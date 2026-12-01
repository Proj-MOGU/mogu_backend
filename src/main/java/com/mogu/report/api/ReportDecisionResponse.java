package com.mogu.report.api;

import com.mogu.report.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record ReportDecisionResponse(
        @Schema(description = "판단 결과") ReportDecisionResult result,

        @Schema(description = "처분 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID dispositionId,

        @Schema(description = "판단 운영자 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID operatorId,

        @Schema(description = "처리 사유") String reason,

        @Schema(description = "판단 시각", example = "2026-12-01T12:00:00Z")
        Instant decidedAt) {
    public static ReportDecisionResponse from(ReportDecisionView value) {
        return new ReportDecisionResponse(
                value.result(), value.dispositionId(), value.operatorId(), value.reason(), value.decidedAt());
    }
}
