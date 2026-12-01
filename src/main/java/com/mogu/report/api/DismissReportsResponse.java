package com.mogu.report.api;

import com.mogu.report.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.*;

public record DismissReportsResponse(
        @Schema(description = "기각된 신고 ID 목록", example = "[\"00000000-0000-7000-8000-000000000001\"]")
        List<UUID> dismissedReportIds) {
    public DismissReportsResponse {
        dismissedReportIds = List.copyOf(dismissedReportIds);
    }
}
