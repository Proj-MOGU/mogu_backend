package com.mogu.report.api;

import com.mogu.report.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.*;

public record DismissReportsRequest(
        @Schema(description = "신고 ID 목록", example = "[\"00000000-0000-7000-8000-000000000001\"]")
        @NotNull(message = "필수값을 입력해 주세요.")
        @Size(min = 1, max = 100, message = "신고는 1개 이상 100개 이하로 입력해 주세요.")
        List<@NotNull(message = "신고 ID를 입력해 주세요.") UUID> reportIds,

        @Schema(description = "처리 사유")
        @NotBlank(message = "사유를 입력해 주세요.")
        @Size(max = 1000, message = "사유는 1000자 이하여야 합니다.")
        String reason) {}
