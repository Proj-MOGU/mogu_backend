package com.mogu.sanction.api;

import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.*;

public record LiftRequest(
        @Schema(description = "처리 사유")
        @NotBlank(message = "사유를 입력해 주세요.")
        @Size(max = 1000, message = "사유는 1000자 이하여야 합니다.")
        String reason,

        @Schema(description = "재인증 소셜 제공자") @NotBlank(message = "소셜 제공자를 입력해 주세요.")
        String provider,

        @Schema(description = "재인증 ID Token") @NotBlank(message = "ID Token을 입력해 주세요.")
        String idToken) {}
