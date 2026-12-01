package com.mogu.sanction.api;

import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record LiftResponse(
        @Schema(description = "해제 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID liftId,

        @Schema(description = "처분 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID dispositionId,

        @Schema(description = "해제 시각", example = "2026-12-01T12:00:00Z")
        Instant liftedAt) {
    public static LiftResponse from(com.mogu.sanction.application.LiftResult result) {
        return new LiftResponse(result.liftId(), result.dispositionId(), result.liftedAt());
    }
}
