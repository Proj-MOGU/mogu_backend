package com.mogu.sanction.api;

import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record DispositionHistoryResponse(
        @Schema(description = "처분 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID dispositionId,

        @Schema(description = "처분 종류") DispositionType type,
        @Schema(description = "기간 정지 일수") Integer durationDays,

        @Schema(description = "처분 시작 시각", example = "2026-12-01T12:00:00Z")
        Instant startsAt,

        @Schema(description = "처분 종료 시각. 경고와 영구 정지는 null", example = "2026-12-01T12:00:00Z")
        Instant endsAt,

        @Schema(description = "신고 사유 코드") ReasonCode reasonCode,
        @Schema(description = "상세 사유") String detail,

        @Schema(description = "판단 운영자 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID operatorId,

        @Schema(description = "판단 시각", example = "2026-12-01T12:00:00Z")
        Instant decidedAt,

        @Schema(description = "근거 신고 ID 목록", example = "[\"00000000-0000-7000-8000-000000000001\"]")
        List<UUID> reportIds,

        @Schema(description = "해제 이력. 없으면 null") LiftHistoryResponse lift) {
    public static DispositionHistoryResponse from(DispositionHistory value) {
        return new DispositionHistoryResponse(
                value.dispositionId(),
                value.type(),
                value.durationDays(),
                value.startsAt(),
                value.endsAt(),
                value.reasonCode(),
                value.detail(),
                value.operatorId(),
                value.decidedAt(),
                value.reportIds(),
                value.lift() == null ? null : LiftHistoryResponse.from(value.lift()));
    }

    public DispositionHistoryResponse {
        reportIds = List.copyOf(reportIds);
    }
}
