package com.mogu.member.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.MemberId;
import com.mogu.member.application.MyProfileResult;
import com.mogu.member.application.ProfileImageStorage.PresignedUpload;
import com.mogu.member.application.ProfileImageUploadResult;
import com.mogu.member.application.PublicProfileResult;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

class ProfileImageSignedUrlRedactionTest {
    private static final URI SIGNED_URL = URI.create("https://storage.example.com/member/upload/image.png"
            + "?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Credential=test-credential"
            + "&X-Amz-Signature=secret-signature&X-Amz-Security-Token=secret-token");

    private final JsonMapper json = JsonMapper.builder().build();

    @ParameterizedTest(name = "{0}")
    @MethodSource("signedUrlRecords")
    @DisplayName("서명 URL이 있는 일곱 record의 문자열 표현에서 URL 전체를 가린다")
    void redactsSignedUrlInToString(String name, Object record, String urlField) {
        // given / when
        String description = record.toString();

        // then
        assertThat(description)
                .startsWith(name + "[")
                .contains(urlField + "=***")
                .doesNotContain(
                        SIGNED_URL.toString(),
                        "storage.example.com",
                        "X-Amz-",
                        "secret-signature",
                        "secret-token",
                        "test-credential");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("signedUrlRecords")
    @DisplayName("문자열 표현의 마스킹은 일곱 record의 JSON 서명 URL을 바꾸지 않는다")
    void preservesSignedUrlInJson(String name, Object record, String urlField) {
        // given / when
        var body = json.readTree(json.writeValueAsString(record));

        // then
        assertThat(body.get(urlField).asString()).isEqualTo(SIGNED_URL.toString());
    }

    private static Stream<Arguments> signedUrlRecords() {
        MemberId memberId = new MemberId(UUID.fromString("0193a5b0-7c1e-7d2a-9f00-1a2b3c4d5e6f"));
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        Instant expiresAt = now.plusSeconds(600);
        String objectKey = "member/upload/" + memberId.value() + "/0193a5b0-7c1e-7d2a-9f00-1a2b3c4d5e6f.png";
        Map<String, String> headers = Map.of("Content-Type", "image/png", "Content-Length", "1024");
        MyProfileResult myProfile = new MyProfileResult(memberId, "모구러버", "소개", now, true, expiresAt, SIGNED_URL);
        PublicProfileResult publicProfile = new PublicProfileResult(memberId, "모구러버", "소개", SIGNED_URL);
        ProfileImageUploadResult upload = new ProfileImageUploadResult(objectKey, SIGNED_URL, headers, expiresAt);

        return Stream.of(
                Arguments.of("PresignedUpload", new PresignedUpload(SIGNED_URL, headers, expiresAt), "url"),
                Arguments.of("ProfileImageUploadResult", upload, "uploadUrl"),
                Arguments.of("MyProfileResult", myProfile, "profileImageUrl"),
                Arguments.of("PublicProfileResult", publicProfile, "profileImageUrl"),
                Arguments.of("ProfileImageUploadResponse", ProfileImageUploadResponse.from(upload), "uploadUrl"),
                Arguments.of("MyProfileResponse", MyProfileResponse.from(myProfile), "profileImageUrl"),
                Arguments.of("PublicProfileResponse", PublicProfileResponse.from(publicProfile), "profileImageUrl"));
    }
}
