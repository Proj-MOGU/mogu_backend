package com.mogu.member.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileImageTypeTest {
    @Test
    @DisplayName("세 이미지 형식의 서명을 검사한다")
    void matchesSupportedSignatures() {
        // given
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};
        byte[] png = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
        byte[] webp = "RIFF0000WEBP".getBytes(StandardCharsets.US_ASCII);
        // when / then
        assertThat(ProfileImageType.JPEG.matchesSignature(jpeg)).isTrue();
        assertThat(ProfileImageType.PNG.matchesSignature(png)).isTrue();
        assertThat(ProfileImageType.WEBP.matchesSignature(webp)).isTrue();
        for (ProfileImageType type : ProfileImageType.values()) {
            assertThat(type.matchesSignature(new byte[0])).isFalse();
            assertThat(type.matchesSignature("plain text content".getBytes(StandardCharsets.US_ASCII)))
                    .isFalse();
        }
        assertThat(ProfileImageType.PNG.matchesSignature(jpeg)).isFalse();
        assertThat(ProfileImageType.JPEG.matchesSignature(png)).isFalse();
        assertThat(ProfileImageType.WEBP.matchesSignature("RIFF0000WRONG".getBytes(StandardCharsets.US_ASCII)))
                .isFalse();
    }

    @Test
    @DisplayName("콘텐츠 형식은 대소문자를 무시하고 매개변수와 미지원 형식을 거절한다")
    void parsesOnlyExactContentTypesIgnoringCase() {
        // given / when / then
        assertThat(ProfileImageType.fromContentType("IMAGE/PNG")).contains(ProfileImageType.PNG);
        assertThat(ProfileImageType.fromContentType("image/jpeg")).contains(ProfileImageType.JPEG);
        assertThat(ProfileImageType.fromContentType("image/webp")).contains(ProfileImageType.WEBP);
        assertThat(ProfileImageType.fromContentType("image/png; charset=utf-8")).isEmpty();
        assertThat(ProfileImageType.fromContentType(" image/png")).isEmpty();
        assertThat(ProfileImageType.fromContentType("image/gif")).isEmpty();
        assertThat(ProfileImageType.fromContentType(null)).isEmpty();
    }
}
