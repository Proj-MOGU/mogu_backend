package com.mogu.report.api;

import com.mogu.report.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.*;

public record PendingReportPageResponse(
        @Schema(description = "처리 중 신고 목록") List<PendingReportResponse> items,
        @Schema(description = "현재 페이지. 0부터 시작") int page,
        @Schema(description = "페이지 크기") int size,
        @Schema(description = "다음 페이지 존재 여부") boolean hasNext) {
    public PendingReportPageResponse {
        items = List.copyOf(items);
    }

    public static PendingReportPageResponse from(com.mogu.report.application.PendingReportPageResult value) {
        return new PendingReportPageResponse(
                value.items().stream().map(PendingReportResponse::from).toList(),
                value.page(),
                value.size(),
                value.hasNext());
    }
}
