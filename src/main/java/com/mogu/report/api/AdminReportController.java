package com.mogu.report.api;

import com.mogu.common.auth.*;
import com.mogu.common.error.ErrorResponse;
import com.mogu.report.application.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "신고 관리")
@RequestMapping("/api/admin/reports")
public class AdminReportController {
    private final ReportDismissalService dismissals;
    private final ReportQueryService queries;

    public AdminReportController(ReportDismissalService dismissals, ReportQueryService queries) {
        this.dismissals = dismissals;
        this.queries = queries;
    }

    @PostMapping("/dismissals")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "신고를 일괄 기각한다")
    @ApiResponse(
            responseCode = "201",
            description = "신고 기각",
            content = @Content(schema = @Schema(implementation = DismissReportsResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "COMMON_INVALID_INPUT, REPORT_INVALID_REPORT_IDS, REPORT_INVALID_REASON",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "AUTH_UNAUTHORIZED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "AUTH_OPERATOR_REQUIRED, REPORT_OPERATOR_CONFLICT_OF_INTEREST",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "REPORT_NOT_FOUND",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "REPORT_ALREADY_DECIDED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public DismissReportsResponse dismiss(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId,
            @Valid @RequestBody DismissReportsRequest request) {
        return new DismissReportsResponse(
                dismissals.dismiss(new DismissReportsCommand(operatorId, request.reportIds(), request.reason())));
    }

    @GetMapping
    @Operation(summary = "처리 중인 신고 목록을 조회한다")
    @ApiResponse(
            responseCode = "200",
            description = "처리 중 신고 목록",
            content = @Content(schema = @Schema(implementation = PendingReportPageResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "COMMON_INVALID_INPUT",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "AUTH_UNAUTHORIZED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "AUTH_OPERATOR_REQUIRED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public PendingReportPageResponse pending(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지는 0 이상이어야 합니다.") int page,
            @RequestParam(defaultValue = "20")
                    @Min(value = 1, message = "크기는 1 이상이어야 합니다.")
                    @Max(value = 100, message = "크기는 100 이하여야 합니다.")
                    int size) {
        return PendingReportPageResponse.from(queries.findPending(page, size));
    }

    @GetMapping("/{reportId}")
    @Operation(summary = "신고 상세를 조회한다")
    @ApiResponse(
            responseCode = "200",
            description = "신고 상세",
            content = @Content(schema = @Schema(implementation = ReportDetailResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "COMMON_INVALID_INPUT",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "AUTH_UNAUTHORIZED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "AUTH_OPERATOR_REQUIRED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "REPORT_NOT_FOUND",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ReportDetailResponse detail(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId, @PathVariable UUID reportId) {
        return ReportDetailResponse.from(queries.getDetail(reportId));
    }
}
