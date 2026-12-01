package com.mogu.member.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ProfileImageUploadRequest(
        @Schema(
                description = "사진 형식: image/jpeg, image/png, image/webp",
                example = "image/png",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "사진 형식을 입력해 주세요.")
        String contentType,

        @Schema(description = "사진 크기(바이트). 1~5242880", example = "1024", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "사진 크기를 입력해 주세요.")
        @Positive(message = "사진 크기는 1바이트 이상이어야 합니다.")
        Long contentLength) {}
