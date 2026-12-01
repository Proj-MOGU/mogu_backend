package com.mogu.member.application;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

public record ProfileImageUploadResult(
        String objectKey, URI uploadUrl, Map<String, String> uploadHeaders, Instant expiresAt) {
    public ProfileImageUploadResult {
        uploadHeaders = Map.copyOf(uploadHeaders);
    }

    @Override
    public String toString() {
        return "ProfileImageUploadResult[objectKey=" + objectKey + ", uploadUrl=***, uploadHeaders=" + uploadHeaders
                + ", expiresAt=" + expiresAt + "]";
    }
}
