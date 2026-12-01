package com.mogu.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileImageKeyTest {
    @Test
    @DisplayName("발급한 키의 형식과 소유 회원을 복원한다")
    void issuesAndParsesOwnedKeys() {
        // given
        MemberId owner = new MemberId(UUID.randomUUID());
        // when / then
        for (ProfileImageType type : ProfileImageType.values()) {
            ProfileImageKey key = ProfileImageKey.issue(owner, type);
            assertThat(ProfileImageKey.parse(key.value())).isEqualTo(key);
            assertThat(key.type()).isEqualTo(type);
            assertThat(key.ownedBy(owner)).isTrue();
            assertThat(key.ownedBy(new MemberId(UUID.randomUUID()))).isFalse();
        }
    }

    @Test
    @DisplayName("URL과 경로 우회 및 대문자 UUID와 잘못된 확장자와 공백을 거절한다")
    void rejectsUnissuedKeyFormats() {
        // given
        String key = "member/profile/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png";
        String[] invalid = {
            null,
            "https://example.com/a.png",
            "../" + key,
            key.replace("bbbbbbbb", "BBBBBBBB"),
            key.replace("aaaaaaaa", "AAAAAAAA"),
            key.replace(".png", ".gif"),
            " " + key,
            key + " ",
            key + "\n",
            "member/profile/" + "a".repeat(201)
        };
        // when / then
        for (String value : invalid)
            assertThatThrownBy(() -> ProfileImageKey.parse(value))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            error -> assertThat(error.errorCode()).isEqualTo(MemberErrorCode.INVALID_PROFILE_IMAGE));
    }

    @Test
    @DisplayName("과거 저장 키는 현재 형식 검사 없이 원문 그대로 복원한다")
    void restoresLegacyStoredKeyWithoutValidation() {
        // given
        String legacy = "legacy/member/old-image.gif";
        // when
        ProfileImageKey restored = ProfileImageKey.reconstitute(legacy);
        // then
        assertThat(restored.value()).isEqualTo(legacy);
        assertThatThrownBy(() -> ProfileImageKey.parse(legacy)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("저장 키를 복원할 때도 null과 빈 문자열은 거절한다")
    void rejectsMissingStoredKey() {
        // given / when / then
        assertThatThrownBy(() -> ProfileImageKey.reconstitute(null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ProfileImageKey.reconstitute("")).isInstanceOf(BusinessException.class);
    }
}
