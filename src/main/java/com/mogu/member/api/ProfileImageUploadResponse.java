package com.mogu.member.api;

import com.mogu.member.application.ProfileImageUploadResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;
import java.time.Instant;
import java.util.Map;

public record ProfileImageUploadResponse(
        @Schema(
                description = "업로드 키. 확정 때 그대로 보낸다",
                example = "member/upload/{memberId}/{imageId}.png",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String objectKey,

        @Schema(
                description = "저장소에 사진을 직접 업로드할 주소. 만료 전에 사용",
                example = "https://storage.example.com/upload",
                requiredMode = Schema.RequiredMode.REQUIRED)
        URI uploadUrl,

        @Schema(
                description = "업로드 HTTP 메서드",
                example = "PUT",
                allowableValues = "PUT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String uploadMethod,

        @Schema(
                description = "업로드 요청에 그대로 보낼 Content-Type과 Content-Length 헤더",
                example = "{\"Content-Type\":\"image/png\",\"Content-Length\":\"1024\"}",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Map<String, String> uploadHeaders,

        @Schema(
                description = "업로드 주소 만료 시각(UTC)",
                example = "2026-12-01T10:10:00Z",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant expiresAt) {
    public ProfileImageUploadResponse {
        uploadHeaders = Map.copyOf(uploadHeaders);
    }

    static ProfileImageUploadResponse from(ProfileImageUploadResult result) {
        return new ProfileImageUploadResponse(
                result.objectKey(), result.uploadUrl(), "PUT", result.uploadHeaders(), result.expiresAt());
    }

    @Override
    public String toString() {
        return "ProfileImageUploadResponse[objectKey=" + objectKey + ", uploadUrl=***, uploadMethod=" + uploadMethod
                + ", uploadHeaders=" + uploadHeaders + ", expiresAt=" + expiresAt + "]";
    }
}
