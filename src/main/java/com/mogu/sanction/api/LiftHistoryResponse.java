package com.mogu.sanction.api;

import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record LiftHistoryResponse(
        @Schema(description = "해제 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID liftId,

        @Schema(description = "판단 운영자 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID operatorId,

        @Schema(description = "처리 사유") String reason,

        @Schema(description = "해제 시각", example = "2026-12-01T12:00:00Z")
        Instant liftedAt) {
    public static LiftHistoryResponse from(LiftHistory value) {
        return new LiftHistoryResponse(value.liftId(), value.operatorId(), value.reason(), value.liftedAt());
    }
}
