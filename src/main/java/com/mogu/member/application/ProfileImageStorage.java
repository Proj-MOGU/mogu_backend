package com.mogu.member.application;

import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

public interface ProfileImageStorage {
    PresignedUpload presignUpload(ProfileImageUploadKey key, ProfileImageType type, long contentLength, Duration ttl);

    boolean copy(ProfileImageUploadKey from, ProfileImageKey to);

    URI presignView(ProfileImageKey key, Duration ttl);

    Optional<StoredImage> inspect(ProfileImageKey key, int headBytes);

    void delete(String objectKey);

    record PresignedUpload(URI url, Map<String, String> headers, Instant expiresAt) {
        public PresignedUpload {
            headers = Map.copyOf(headers);
        }

        @Override
        public String toString() {
            return "PresignedUpload[url=***, headers=" + headers + ", expiresAt=" + expiresAt + "]";
        }
    }

    record StoredImage(long size, String contentType, byte[] head) {
        public StoredImage {
            head = head.clone();
        }

        @Override
        public byte[] head() {
            return head.clone();
        }
    }
}
