package com.mogu.sanction.api;

import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public record DispositionResponse(
        @Schema(description = "처분 ID", example = "00000000-0000-7000-8000-000000000001")
        UUID dispositionId,

        @Schema(description = "처분 종류") DispositionType type,

        @Schema(description = "처분 시작 시각", example = "2026-12-01T12:00:00Z")
        Instant startsAt,

        @Schema(description = "처분 종료 시각. 경고와 영구 정지는 null", example = "2026-12-01T12:00:00Z")
        Instant endsAt) {
    public static DispositionResponse from(com.mogu.sanction.application.DispositionResult result) {
        return new DispositionResponse(result.dispositionId(), result.type(), result.startsAt(), result.endsAt());
    }
}
