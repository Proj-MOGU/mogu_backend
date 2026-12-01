package com.mogu.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileImageUploadKeyTest {
    @Test
    @DisplayName("발급한 키의 형식과 소유 회원을 복원한다")
    void issuesAndParsesOwnedKeys() {
        // given
        MemberId owner = new MemberId(UUID.randomUUID());
        // when / then
        for (ProfileImageType type : ProfileImageType.values()) {
            ProfileImageUploadKey key = ProfileImageUploadKey.issue(owner, type);
            assertThat(ProfileImageUploadKey.parse(key.value())).isEqualTo(key);
            assertThat(key.type()).isEqualTo(type);
            assertThat(key.ownedBy(owner)).isTrue();
            assertThat(key.ownedBy(new MemberId(UUID.randomUUID()))).isFalse();
        }
    }

    @Test
    @DisplayName("URL과 경로 우회 및 대문자 UUID와 잘못된 확장자와 공백을 거절한다")
    void rejectsUnissuedKeyFormats() {
        // given
        String key = "member/upload/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png";
        String[] invalid = {
            null,
            "member/profile/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png",
            "https://example.com/a.png",
            "../" + key,
            key.replace("bbbbbbbb", "BBBBBBBB"),
            key.replace("aaaaaaaa", "AAAAAAAA"),
            key.replace(".png", ".gif"),
            " " + key,
            key + " ",
            key + "\n",
            "member/upload/" + "a".repeat(201)
        };
        // when / then
        for (String value : invalid)
            assertThatThrownBy(() -> ProfileImageUploadKey.parse(value))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            error -> assertThat(error.errorCode()).isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }
}
