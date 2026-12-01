package com.mogu.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.member.domain.MemberErrorCode;
import com.mogu.member.domain.MemberProfile;
import com.mogu.member.domain.MemberProfileRepository;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ProfileImageServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456789Z");
    private static final Instant DB_NOW = NOW.truncatedTo(ChronoUnit.MICROS);
    private static final long MAX_SIZE = 5 * 1024 * 1024;
    private final MemberId memberId = new MemberId(UUID.randomUUID());
    private final MemberProfile profile = MemberProfile.create(memberId, NOW.minusSeconds(60));
    private final MemberProfileRepository profiles = mock(MemberProfileRepository.class);
    private final ProfileImageCleanupRepository cleanup = mock(ProfileImageCleanupRepository.class);
    private final FakeStorage storage = new FakeStorage();
    private final MemberProperties properties = new MemberProperties(null);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final MemberProfileService profileService =
            new MemberProfileService(profiles, clock, properties, cleanup, storage);
    private final ProfileImageCleanupService cleanupService = new ProfileImageCleanupService(cleanup, storage, clock);
    private final ProfileImageService service =
            new ProfileImageService(profiles, cleanup, storage, profileService, properties, clock, cleanupService);

    @ParameterizedTest
    @EnumSource(ProfileImageType.class)
    @DisplayName("허용된 형식은 회원 소유 키와 업로드 대기를 만들고 서명 결과를 반환한다")
    void issuesUploadForSupportedTypes(ProfileImageType type) {
        // given
        when(profiles.existsById(memberId)).thenReturn(true);
        // when
        var result = service.issueUploadUrl(memberId, type.contentType().toUpperCase(Locale.ROOT), MAX_SIZE);
        // then
        ProfileImageUploadKey key = ProfileImageUploadKey.parse(result.objectKey());
        assertThat(key.ownedBy(memberId)).isTrue();
        assertThat(key.type()).isEqualTo(type);
        verify(cleanup).registerUpload(key, memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
        assertThat(result.uploadUrl()).isEqualTo(FakeStorage.UPLOAD_URL);
        assertThat(result.uploadHeaders())
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of("Content-Type", type.contentType(), "Content-Length", Long.toString(MAX_SIZE)));
        assertThat(result.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
        assertThat(storage.uploadTtl).isEqualTo(Duration.ofMinutes(10));
        assertThat(storage.uploadKey).isEqualTo(key);
    }

    @Test
    @DisplayName("최소 크기 1바이트는 업로드 주소를 발급한다")
    void acceptsMinimumUploadSize() {
        // given
        when(profiles.existsById(memberId)).thenReturn(true);
        // when
        var result = service.issueUploadUrl(memberId, "image/png", 1);
        // then
        assertThat(result.uploadHeaders()).containsEntry("Content-Length", "1");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"image/gif", "text/plain", "image/png; charset=utf-8", " image/png", "image/png "})
    @DisplayName("지원하지 않는 형식은 대기 행과 서명을 만들지 않는다")
    void rejectsUnsupportedContentType(String type) {
        // given
        when(profiles.existsById(memberId)).thenReturn(true);
        // when / then
        assertError(() -> service.issueUploadUrl(memberId, type, 12), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verifyNoInteractions(cleanup);
        assertThat(storage.uploadKey).isNull();
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 5242881, Long.MAX_VALUE})
    @DisplayName("0 이하 또는 5MB 초과 크기는 발급을 거절한다")
    void rejectsInvalidUploadSize(long size) {
        // given
        when(profiles.existsById(memberId)).thenReturn(true);
        // when / then
        assertError(() -> service.issueUploadUrl(memberId, "image/png", size), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verifyNoInteractions(cleanup);
        assertThat(storage.uploadKey).isNull();
    }

    @Test
    @DisplayName("없는 회원은 대기 행과 서명을 만들지 않고 프로필 없음 오류를 반환한다")
    void rejectsMissingProfileDuringIssue() {
        // given / when / then
        assertError(() -> service.issueUploadUrl(memberId, "image/png", 12), MemberErrorCode.PROFILE_NOT_FOUND);
        verifyNoInteractions(cleanup);
        assertThat(storage.uploadKey).isNull();
    }

    @Test
    @DisplayName("서명 발급 실패는 안전한 저장소 오류 코드로 바꾼다")
    void translatesUploadStorageFailure() {
        // given
        when(profiles.existsById(memberId)).thenReturn(true);
        storage.uploadFailure = new ProfileImageStorageException();
        // when / then
        assertError(
                () -> service.issueUploadUrl(memberId, "image/png", 12),
                MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(ProfileImageType.class)
    @DisplayName("발급한 키의 크기 형식 서명이 맞으면 실제 프로필 서비스를 통해 확정한다")
    void confirmsIssuedImage(ProfileImageType type) {
        // given
        ProfileImageUploadKey key = issuedImage(type);
        // when
        var result = service.confirm(memberId, key.value());
        // then
        assertThat(profile.profileImageKey()).isEqualTo(storage.copies.getFirst());
        assertThat(result.profileImageUrl()).isEqualTo(FakeStorage.VIEW_URL);
        assertThat(storage.copies).hasSize(1);
        assertThat(storage.copies.getFirst().value()).isNotEqualTo(key.value());
        assertThat(storage.copies.getFirst().ownedBy(memberId)).isTrue();
        assertThat(storage.copies.getFirst().type()).isEqualTo(type);
        assertThat(storage.inspectedKeys).containsExactly(storage.copies.getFirst());
        assertThat(storage.headBytes).isEqualTo(12);
        assertThat(storage.viewTtl).isEqualTo(Duration.ofMinutes(10));
        verify(cleanup).consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10)));
        verify(profiles).update(profile);
        verify(cleanup).scheduleDeletion(storage.copies.getFirst(), memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
        verify(cleanup).delete(storage.copies.getFirst().value());
    }

    @Test
    @DisplayName("5MB 경계 크기의 객체는 확정할 수 있다")
    void confirmsMaximumStoredSize() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        storage.uploads.put(
                key, new ProfileImageStorage.StoredImage(MAX_SIZE, "image/png", signature(ProfileImageType.PNG)));
        // when
        service.confirm(memberId, key.value());
        // then
        assertThat(profile.profileImageKey()).isEqualTo(storage.copies.getFirst());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"https://example.com/a.png", "../a.png", "member/profile/not-a-key.png"})
    @DisplayName("임의 URL과 잘못된 키는 저장소 확인 전에 거절한다")
    void rejectsMalformedKey(String value) {
        // given / when / then
        assertError(() -> service.confirm(memberId, value), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertThat(storage.inspections).isZero();
        assertThat(storage.copies).isEmpty();
        verifyNoInteractions(profiles, cleanup);
    }

    @Test
    @DisplayName("다른 회원 키는 저장소 확인 전에 거절한다")
    void rejectsForeignKey() {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(new MemberId(UUID.randomUUID()), ProfileImageType.PNG);
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertThat(storage.inspections).isZero();
        assertThat(storage.copies).isEmpty();
        verifyNoInteractions(profiles, cleanup);
    }

    @Test
    @DisplayName("객체가 없으면 업로드 대기를 소비하지 않는다")
    void rejectsMissingObject() {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
        assertThat(storage.images).isEmpty();
        assertThat(storage.inspections).isZero();
        verifyNoInteractions(profiles);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 5242881})
    @DisplayName("저장소 객체가 비어 있거나 크기를 초과하면 확정하지 않는다")
    void rejectsInvalidStoredSize(long size) {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        storage.uploads.put(
                key, new ProfileImageStorage.StoredImage(size, "image/png", signature(ProfileImageType.PNG)));
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verifyNoInteractions(profiles);
        assertThat(storage.images).containsKey(storage.copies.getFirst());
        assertThat(storage.inspectedKeys).containsExactly(storage.copies.getFirst());
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
        assertThat(profile.profileImageKey()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"image/jpeg", "text/plain", "image/png; charset=utf-8"})
    @DisplayName("객체 형식이 키의 형식과 다르면 확정하지 않는다")
    void rejectsMismatchedStoredContentType(String contentType) {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        storage.uploads.put(key, new ProfileImageStorage.StoredImage(12, contentType, signature(ProfileImageType.PNG)));
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verifyNoInteractions(profiles);
        assertThat(storage.images).containsKey(storage.copies.getFirst());
        assertThat(storage.inspectedKeys).containsExactly(storage.copies.getFirst());
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(ProfileImageType.class)
    @DisplayName("이미지 형식 헤더를 붙인 텍스트는 파일 서명이 달라 거절한다")
    void rejectsInvalidSignature(ProfileImageType type) {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, type);
        storage.uploads.put(
                key,
                new ProfileImageStorage.StoredImage(
                        12, type.contentType(), "not an image".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verifyNoInteractions(profiles);
        assertThat(storage.images).containsKey(storage.copies.getFirst());
        assertThat(storage.inspectedKeys).containsExactly(storage.copies.getFirst());
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
    }

    @Test
    @DisplayName("정상 객체라도 발급 대기가 없으면 실제 프로필 서비스가 거절한다")
    void rejectsUnissuedKey() {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        storage.uploads.put(key, validImage(ProfileImageType.PNG));
        when(profiles.findByIdForUpdate(memberId)).thenReturn(Optional.of(profile));
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verify(cleanup).consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10)));
        verify(profiles, never()).update(any());
        assertThat(profile.profileImageKey()).isNull();
        assertQueuedCopy();
    }

    @Test
    @DisplayName("발급 대기가 만료되어 소비되지 않으면 정상 객체도 확정하지 않는다")
    void rejectsExpiredUpload() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        when(cleanup.consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10))))
                .thenReturn(false);
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertThat(profile.profileImageKey()).isNull();
        assertQueuedCopy();
        verify(profiles, never()).update(any());
    }

    @Test
    @DisplayName("같은 키를 두 번 확정하면 실제 프로필 서비스가 두 번째를 거절한다")
    void rejectsRepeatedConfirmation() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        when(cleanup.consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10))))
                .thenReturn(true, false);
        service.confirm(memberId, key.value());
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        verify(profiles, times(1)).update(profile);
        assertThat(profile.profileImageKey()).isEqualTo(storage.copies.getFirst());
        assertQueuedCopy(1);
        verify(cleanup, times(1)).delete(any());
    }

    @Test
    @DisplayName("교체 확정은 이전 키만 정리 예약하고 새 키를 저장한다")
    void schedulesPreviousImageOnReplacement() {
        // given
        ProfileImageKey previous = ProfileImageKey.issue(memberId, ProfileImageType.JPEG);
        profile.changeProfileImage(previous, DB_NOW.minusSeconds(10));
        ProfileImageUploadKey next = issuedImage(ProfileImageType.PNG);
        // when
        service.confirm(memberId, next.value());
        // then
        assertThat(profile.profileImageKey()).isEqualTo(storage.copies.getFirst());
        var order = inOrder(cleanup, profiles);
        order.verify(cleanup)
                .scheduleDeletion(storage.copies.getFirst(), memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
        order.verify(cleanup).consumeUpload(next, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10)));
        order.verify(cleanup).delete(storage.copies.getFirst().value());
        order.verify(cleanup).scheduleDeletion(previous, memberId, DB_NOW, DB_NOW);
        order.verify(profiles).update(profile);
        assertThat(storage.deletions).isEmpty();
    }

    @Test
    @DisplayName("검사 중 저장소 오류는 503으로 바꾸고 복사본 정리 대기를 남긴다")
    void translatesInspectionFailure() {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        storage.uploads.put(key, validImage(ProfileImageType.PNG));
        storage.inspectionFailure = new ProfileImageStorageException();
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
        verifyNoInteractions(profiles);
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
    }

    @Test
    @DisplayName("저장소에서 객체를 확인해도 회원이 없으면 프로필 없음 오류를 반환한다")
    void rejectsProfileMissingAtConfirmation() {
        // given
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
        storage.uploads.put(key, validImage(ProfileImageType.PNG));
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.PROFILE_NOT_FOUND);
        assertQueuedCopy();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
    }

    @Test
    @DisplayName("사진 삭제는 이전 키를 정리 예약하고 반복해도 객체를 직접 삭제하지 않는다")
    void removesImageIdempotently() {
        // given
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        profile.changeProfileImage(key, DB_NOW.minusSeconds(10));
        when(profiles.findByIdForUpdate(memberId)).thenReturn(Optional.of(profile));
        // when
        service.remove(memberId);
        service.remove(memberId);
        // then
        assertThat(profile.profileImageKey()).isNull();
        verify(cleanup, times(1)).scheduleDeletion(key, memberId, DB_NOW, DB_NOW);
        assertThat(storage.deletions).isEmpty();
        assertThat(storage.inspections).isZero();
    }

    @Test
    @DisplayName("사진 삭제는 업로드 주소 유효 시간 설정과 무관하게 즉시 정리를 예약한다")
    void schedulesRemovalImmediatelyDespiteConfiguredUploadTtl() {
        // given
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        profile.changeProfileImage(key, DB_NOW.minusSeconds(10));
        when(profiles.findByIdForUpdate(memberId)).thenReturn(Optional.of(profile));
        MemberProperties configured = new MemberProperties(
                null, new MemberProperties.ProfileImage(null, Duration.ofSeconds(30), null, null, null, null, null));
        MemberProfileService configuredService =
                new MemberProfileService(profiles, clock, configured, cleanup, storage);
        // when
        configuredService.removeProfileImage(memberId);
        // then
        verify(cleanup).scheduleDeletion(key, memberId, DB_NOW, DB_NOW);
        assertThat(profile.profileImageKey()).isNull();
        assertThat(storage.deletions).isEmpty();
    }

    @Test
    @DisplayName("정상 프로필 키도 업로드 키로 제출하면 복사 전에 거절한다")
    void rejectsProfileKeyAsUploadKey() {
        // given
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertThat(storage.copies).isEmpty();
        assertThat(storage.inspectedKeys).isEmpty();
        verifyNoInteractions(profiles, cleanup);
    }

    @Test
    @DisplayName("복사 저장소 오류는 503으로 바꾸고 복사본 정리 대기를 남긴다")
    void translatesCopyFailure() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        storage.copyFailure = new ProfileImageStorageException();
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
        assertQueuedCopy();
        assertThat(storage.inspectedKeys).isEmpty();
        assertThat(profile.profileImageKey()).isNull();
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
        verify(profiles, never()).update(any());
    }

    @Test
    @DisplayName("복사 성공 뒤 검사할 객체가 없으면 400을 반환하고 복사본 정리 대기를 보존한다")
    void rejectsMissingCopyAtInspection() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        storage.afterCopy = () -> storage.images.clear();
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertQueuedCopy();
        assertThat(storage.inspectedKeys).containsExactly(storage.copies.getFirst());
        verify(cleanup, never()).consumeUpload(any(), any(), any(), any());
        verify(profiles, never()).update(any());
        assertThat(profile.profileImageKey()).isNull();
    }

    @Test
    @DisplayName("복사와 검사 사이 및 확정 뒤 원본을 덮어써도 검사한 프로필 복사본은 보존된다")
    void confirmsCopySnapshotDespiteSourceOverwrite() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        byte[] original = storage.uploads.get(key).head();
        ProfileImageStorage.StoredImage overwritten = new ProfileImageStorage.StoredImage(
                12, "image/png", "not an image".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        storage.afterCopy = () -> storage.uploads.put(key, overwritten);
        // when
        service.confirm(memberId, key.value());
        storage.uploads.put(key, overwritten);
        // then
        ProfileImageKey saved = profile.profileImageKey();
        assertThat(storage.inspectedKeys).containsExactly(saved);
        assertThat(storage.images.get(saved).head()).containsExactly(original);
        assertThat(Arrays.equals(storage.uploads.get(key).head(), original)).isFalse();
        assertThat(storage.images.get(saved).size()).isEqualTo(overwritten.size());
        assertThat(storage.images.get(saved).contentType()).isEqualTo(overwritten.contentType());
        verify(cleanup).delete(saved.value());
        verify(profiles).update(profile);
    }

    @Test
    @DisplayName("사진 삭제 뒤에도 이미 소비한 업로드 키를 다시 확정할 수 없다")
    void rejectsConfirmationAfterRemoval() {
        // given
        ProfileImageUploadKey key = issuedImage(ProfileImageType.PNG);
        when(cleanup.consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10))))
                .thenReturn(true, false);
        service.confirm(memberId, key.value());
        ProfileImageKey saved = profile.profileImageKey();
        service.remove(memberId);
        // when / then
        assertError(() -> service.confirm(memberId, key.value()), MemberErrorCode.INVALID_PROFILE_IMAGE);
        assertThat(profile.profileImageKey()).isNull();
        verify(cleanup).scheduleDeletion(saved, memberId, DB_NOW, DB_NOW);
        assertQueuedCopy(1);
        verify(profiles, times(2)).update(profile);
    }

    private ProfileImageUploadKey issuedImage(ProfileImageType type) {
        when(profiles.existsById(memberId)).thenReturn(true);
        when(profiles.findByIdForUpdate(memberId)).thenReturn(Optional.of(profile));
        ProfileImageUploadKey key = ProfileImageUploadKey.parse(
                service.issueUploadUrl(memberId, type.contentType(), 12).objectKey());
        when(cleanup.consumeUpload(key, memberId, DB_NOW, DB_NOW.plus(Duration.ofMinutes(10))))
                .thenReturn(true);
        storage.uploads.put(key, validImage(type));
        return key;
    }

    private void assertQueuedCopy() {
        assertQueuedCopy(0);
    }

    private void assertQueuedCopy(int index) {
        ProfileImageKey copy = storage.copies.get(index);
        verify(cleanup).scheduleDeletion(copy, memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
        verify(cleanup, never()).delete(copy.value());
        assertThat(storage.deletions).isEmpty();
    }

    private static ProfileImageStorage.StoredImage validImage(ProfileImageType type) {
        return new ProfileImageStorage.StoredImage(12, type.contentType(), signature(type));
    }

    private static byte[] signature(ProfileImageType type) {
        return switch (type) {
            case JPEG -> new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
            case PNG -> new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
            case WEBP -> new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        };
    }

    private static void assertError(Runnable action, MemberErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(expected));
    }

    private class FakeStorage implements ProfileImageStorage {
        private static final URI UPLOAD_URL = URI.create("https://storage.example.test/upload");
        private static final URI VIEW_URL = URI.create("https://storage.example.test/view");
        private final Map<ProfileImageUploadKey, StoredImage> uploads = new HashMap<>();
        private final List<ProfileImageKey> copies = new ArrayList<>();
        private final List<ProfileImageKey> inspectedKeys = new ArrayList<>();
        private final Map<ProfileImageKey, StoredImage> images = new HashMap<>();
        private final List<String> deletions = new ArrayList<>();
        private ProfileImageUploadKey uploadKey;
        private Duration uploadTtl;
        private Duration viewTtl;
        private int inspections;
        private int headBytes;
        private ProfileImageStorageException uploadFailure;
        private ProfileImageStorageException inspectionFailure;
        private ProfileImageStorageException copyFailure;
        private Runnable afterCopy = () -> {};

        @Override
        public PresignedUpload presignUpload(
                ProfileImageUploadKey key, ProfileImageType type, long length, Duration ttl) {
            if (uploadFailure != null) throw uploadFailure;
            uploadKey = key;
            uploadTtl = ttl;
            return new PresignedUpload(
                    UPLOAD_URL,
                    Map.of("Content-Type", type.contentType(), "Content-Length", Long.toString(length)),
                    NOW.plus(ttl));
        }

        @Override
        public boolean copy(ProfileImageUploadKey from, ProfileImageKey to) {
            verify(cleanup).scheduleDeletion(to, memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
            copies.add(to);
            if (copyFailure != null) throw copyFailure;
            StoredImage source = uploads.get(from);
            if (source == null) return false;
            images.put(to, new StoredImage(source.size(), source.contentType(), source.head()));
            afterCopy.run();
            return true;
        }

        @Override
        public URI presignView(ProfileImageKey key, Duration ttl) {
            viewTtl = ttl;
            return VIEW_URL;
        }

        @Override
        public Optional<StoredImage> inspect(ProfileImageKey key, int bytes) {
            inspections++;
            inspectedKeys.add(key);
            headBytes = bytes;
            if (inspectionFailure != null) throw inspectionFailure;
            return Optional.ofNullable(images.get(key));
        }

        @Override
        public void delete(String key) {
            deletions.add(key);
        }
    }
}
