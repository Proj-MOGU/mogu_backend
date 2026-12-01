package com.mogu.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.MemberId;
import com.mogu.member.domain.Bio;
import com.mogu.member.domain.MemberProfile;
import com.mogu.member.domain.Nickname;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberProfileMapperTest {
    private final MemberProfileMapper mapper = new MemberProfileMapper();

    @Test
    @DisplayName("저장된 엔티티의 식별자와 가입 시각으로 도메인을 복원한다")
    void mapsToDomain() {
        // given
        UUID memberId = UUID.randomUUID();
        Instant registeredAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant createdAt = registeredAt.plusSeconds(10).truncatedTo(ChronoUnit.MICROS);
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(memberId, registeredAt, createdAt);

        // when
        MemberProfile profile = mapper.toDomain(entity);

        // then
        assertThat(profile.memberId()).isEqualTo(new MemberId(memberId));
        assertThat(profile.registeredAt()).isEqualTo(registeredAt);
        assertThat(profile.nickname()).isNull();
        assertThat(profile.bio().value()).isNull();
        assertThat(profile.nicknameChangedAt()).isNull();
        assertThat(profile.updatedAt()).isNull();
        assertThat(profile.profileImageKey()).isNull();
    }

    @Test
    @DisplayName("도메인과 저장 시각을 삽입 전용 엔티티로 변환한다")
    void mapsToJpaEntity() {
        // given
        MemberId memberId = new MemberId(UUID.randomUUID());
        Instant registeredAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant createdAt = registeredAt.plusSeconds(10).truncatedTo(ChronoUnit.MICROS);
        MemberProfile profile = MemberProfile.create(memberId, registeredAt);

        // when
        MemberProfileJpaEntity entity = mapper.toJpaEntity(profile, createdAt);

        // then
        assertThat(entity.getId()).isEqualTo(memberId.value());
        assertThat(entity.getRegisteredAt()).isEqualTo(registeredAt);
        assertThat(entity.getCreatedAt()).isEqualTo(createdAt);
        assertThat(entity.isNew()).isTrue();
        assertThat(entity.getNickname()).isNull();
        assertThat(entity.getNicknameKey()).isNull();
        assertThat(entity.getBio()).isNull();
        assertThat(entity.getNicknameChangedAt()).isNull();
        assertThat(entity.getUpdatedAt()).isNull();
        assertThat(entity.getProfileImageKey()).isNull();
    }

    @Test
    @DisplayName("엔티티의 모든 프로필 필드를 도메인으로 복원한다")
    void mapsCompleteEntityToDomain() {
        // given
        UUID id = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(id, now.minusSeconds(60), now.minusSeconds(50));
        entity.updateProfile("Star12", "star12", "소개😀", now.minusSeconds(10), now);
        // when
        MemberProfile profile = mapper.toDomain(entity);
        // then
        assertThat(profile.memberId()).isEqualTo(new MemberId(id));
        assertThat(profile.registeredAt()).isEqualTo(now.minusSeconds(60));
        assertThat(profile.nickname()).isEqualTo(Nickname.of("Star12"));
        assertThat(profile.nickname().key()).isEqualTo("star12");
        assertThat(profile.bio()).isEqualTo(Bio.of("소개😀"));
        assertThat(profile.nicknameChangedAt()).isEqualTo(now.minusSeconds(10));
        assertThat(profile.updatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("도메인의 모든 프로필 필드를 엔티티로 변환한다")
    void mapsCompleteDomainToEntity() {
        // given
        MemberId id = new MemberId(UUID.randomUUID());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        MemberProfile profile = MemberProfile.reconstitute(
                id, now.minusSeconds(60), Nickname.of("Sky12"), Bio.of("소개😀"), now.minusSeconds(10), now);
        // when
        MemberProfileJpaEntity entity = mapper.toJpaEntity(profile, now.minusSeconds(50));
        // then
        assertThat(entity.getId()).isEqualTo(id.value());
        assertThat(entity.getRegisteredAt()).isEqualTo(now.minusSeconds(60));
        assertThat(entity.getCreatedAt()).isEqualTo(now.minusSeconds(50));
        assertThat(entity.getNickname()).isEqualTo("Sky12");
        assertThat(entity.getNicknameKey()).isEqualTo("sky12");
        assertThat(entity.getBio()).isEqualTo("소개😀");
        assertThat(entity.getNicknameChangedAt()).isEqualTo(now.minusSeconds(10));
        assertThat(entity.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("현재 입력 정책에 어긋나는 저장된 닉네임과 소개도 원문으로 복원한다")
    void restoresValuesWithoutInputPolicyValidation() {
        // given
        UUID id = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(id, now.minusSeconds(60), now);
        String bio = "  한 소개\n  ";
        entity.updateProfile("Admin1", "admin1", bio, now.minusSeconds(10), now);
        // when
        MemberProfile profile = mapper.toDomain(entity);
        // then
        assertThat(profile.memberId()).isEqualTo(new MemberId(id));
        assertThat(profile.registeredAt()).isEqualTo(now.minusSeconds(60));
        assertThat(profile.nickname().value()).isEqualTo("Admin1");
        assertThat(profile.nickname().key()).isEqualTo("admin1");
        assertThat(profile.bio().value()).isEqualTo(bio);
        assertThat(profile.nicknameChangedAt()).isEqualTo(now.minusSeconds(10));
        assertThat(profile.updatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("엔티티의 사진 키를 도메인 값 객체로 복원한다")
    void mapsProfileImageKeyToDomain() {
        // given
        MemberId id = new MemberId(UUID.randomUUID());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ProfileImageKey key = ProfileImageKey.issue(id, ProfileImageType.PNG);
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(id.value(), now, now);
        entity.updateProfileImageKey(key.value());

        // when
        MemberProfile profile = mapper.toDomain(entity);

        // then
        assertThat(profile.profileImageKey()).isEqualTo(key);
    }

    @Test
    @DisplayName("현재 형식이 아닌 저장 사진 키도 원문으로 복원하고 다시 저장한다")
    void restoresLegacyProfileImageKeyWithoutInputValidation() {
        // given
        UUID id = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        String legacy = "old/member/legacy-image.gif";
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(id, now, now);
        entity.updateProfileImageKey(legacy);

        // when
        MemberProfile profile = mapper.toDomain(entity);

        // then
        assertThat(profile.profileImageKey().value()).isEqualTo(legacy);
        assertThat(mapper.toJpaEntity(profile, now).getProfileImageKey()).isEqualTo(legacy);
    }

    @Test
    @DisplayName("도메인의 사진 키를 엔티티 문자열로 변환한다")
    void mapsProfileImageKeyToEntity() {
        // given
        MemberId id = new MemberId(UUID.randomUUID());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ProfileImageKey key = ProfileImageKey.issue(id, ProfileImageType.WEBP);
        MemberProfile profile = MemberProfile.reconstitute(id, now, null, Bio.of(null), null, now, key);

        // when
        MemberProfileJpaEntity entity = mapper.toJpaEntity(profile, now);

        // then
        assertThat(entity.getProfileImageKey()).isEqualTo(key.value());
    }

    @Test
    @DisplayName("사진을 삭제한 도메인으로 갱신하면 엔티티의 이전 사진 키를 지운다")
    void clearsExistingProfileImageKey() {
        // given
        MemberId id = new MemberId(UUID.randomUUID());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        MemberProfileJpaEntity entity = new MemberProfileJpaEntity(id.value(), now, now);
        entity.updateProfileImageKey(
                ProfileImageKey.issue(id, ProfileImageType.JPEG).value());
        MemberProfile profile = MemberProfile.create(id, now);

        // when
        mapper.updateEntity(profile, entity);

        // then
        assertThat(entity.getProfileImageKey()).isNull();
    }

    @Test
    @DisplayName("엔티티에 저장하는 모든 시각은 반올림 없이 마이크로초로 절삭한다")
    void truncatesPersistedTimestampsToMicros() {
        // given
        MemberId id = new MemberId(UUID.randomUUID());
        Instant now = Instant.parse("2026-12-01T12:00:00.123456789Z");
        MemberProfile profile = MemberProfile.reconstitute(
                id, now.minusSeconds(60), Nickname.of("별명12"), Bio.of(null), now.minusSeconds(10), now);

        // when
        MemberProfileJpaEntity entity = mapper.toJpaEntity(profile, now.minusSeconds(50));

        // then
        assertThat(entity.getRegisteredAt()).isEqualTo(now.minusSeconds(60).truncatedTo(ChronoUnit.MICROS));
        assertThat(entity.getCreatedAt()).isEqualTo(now.minusSeconds(50).truncatedTo(ChronoUnit.MICROS));
        assertThat(entity.getNicknameChangedAt()).isEqualTo(now.minusSeconds(10).truncatedTo(ChronoUnit.MICROS));
        assertThat(entity.getUpdatedAt()).isEqualTo(now.truncatedTo(ChronoUnit.MICROS));
    }
}
