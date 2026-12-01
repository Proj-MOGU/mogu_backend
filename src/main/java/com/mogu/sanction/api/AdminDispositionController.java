package com.mogu.sanction.api;

import com.mogu.common.auth.*;
import com.mogu.common.error.ErrorResponse;
import com.mogu.sanction.application.*;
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
@Tag(name = "제재 관리")
@RequestMapping("/api/admin")
public class AdminDispositionController {
    private final SanctionService sanctions;
    private final DispositionQueryService queries;

    public AdminDispositionController(SanctionService sanctions, DispositionQueryService queries) {
        this.sanctions = sanctions;
        this.queries = queries;
    }

    @PostMapping("/dispositions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "회원에게 처분을 내린다",
            description = "영구 정지는 provider, idToken으로 소셜 재인증을 한다. 앱은 먼저 POST /api/auth/nonce로 nonce를 받아 소셜 로그인을 다시 한다.")
    @ApiResponse(
            responseCode = "201",
            description = "처분 생성",
            content = @Content(schema = @Schema(implementation = DispositionResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description =
                    "COMMON_INVALID_INPUT, SANCTION_INVALID_DURATION, SANCTION_INVALID_REPORT_IDS, SANCTION_INVALID_REASON, SANCTION_REAUTHENTICATION_REQUIRED, SANCTION_REPORT_TARGET_MISMATCH, AUTH_UNSUPPORTED_PROVIDER",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "AUTH_UNAUTHORIZED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description =
                    "AUTH_OPERATOR_REQUIRED, AUTH_REAUTHENTICATION_FAILED, SANCTION_OPERATOR_CONFLICT_OF_INTEREST",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "REPORT_NOT_FOUND",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "REPORT_ALREADY_DECIDED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "503",
            description = "AUTH_PROVIDER_UNAVAILABLE",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public DispositionResponse dispose(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId,
            @Valid @RequestBody DisposeRequest request) {
        return DispositionResponse.from(sanctions.dispose(new DisposeCommand(
                operatorId,
                new MemberId(request.targetMemberId()),
                request.type(),
                request.durationDays(),
                request.reportIds(),
                request.reasonCode(),
                request.detail(),
                request.provider(),
                request.idToken())));
    }

    @PostMapping("/dispositions/{dispositionId}/lift")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "처분을 해제한다",
            description = "provider, idToken으로 소셜 재인증을 한다. 앱은 먼저 POST /api/auth/nonce로 nonce를 받아 소셜 로그인을 다시 한다.")
    @ApiResponse(
            responseCode = "201",
            description = "해제 생성",
            content = @Content(schema = @Schema(implementation = LiftResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description =
                    "COMMON_INVALID_INPUT, SANCTION_INVALID_REASON, SANCTION_REAUTHENTICATION_REQUIRED, AUTH_UNSUPPORTED_PROVIDER",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "AUTH_UNAUTHORIZED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description =
                    "AUTH_OPERATOR_REQUIRED, AUTH_REAUTHENTICATION_FAILED, SANCTION_OPERATOR_CONFLICT_OF_INTEREST",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "SANCTION_DISPOSITION_NOT_FOUND",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "SANCTION_ALREADY_LIFTED, SANCTION_NOT_LIFTABLE",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "503",
            description = "AUTH_PROVIDER_UNAVAILABLE",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public LiftResponse lift(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId,
            @PathVariable UUID dispositionId,
            @Valid @RequestBody LiftRequest request) {
        return LiftResponse.from(sanctions.lift(
                new LiftCommand(operatorId, dispositionId, request.reason(), request.provider(), request.idToken())));
    }

    @GetMapping("/members/{memberId}/dispositions")
    @Operation(summary = "회원의 처분 이력을 조회한다")
    @ApiResponse(
            responseCode = "200",
            description = "처분 이력",
            content =
                    @Content(array = @ArraySchema(schema = @Schema(implementation = DispositionHistoryResponse.class))))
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
    public List<DispositionHistoryResponse> history(
            @Parameter(hidden = true) @LoginOperator OperatorId operatorId, @PathVariable UUID memberId) {
        return queries.findHistory(memberId).stream()
                .map(DispositionHistoryResponse::from)
                .toList();
    }
}
