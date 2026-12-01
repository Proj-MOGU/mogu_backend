package com.mogu.member.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ConfirmProfileImageRequest(
        @Schema(
                description = "서버가 본인에게 발급한 업로드 키. URL은 허용하지 않음",
                example = "member/upload/{memberId}/{imageId}.png",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "사진 객체 키를 입력해 주세요.")
        String objectKey) {}
