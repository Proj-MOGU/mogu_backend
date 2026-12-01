package com.mogu.member.application;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.member.domain.Bio;
import com.mogu.member.domain.MemberErrorCode;
import com.mogu.member.domain.MemberProfile;
import com.mogu.member.domain.MemberProfileRepository;
import com.mogu.member.domain.Nickname;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberProfileService {
    private final MemberProfileRepository repository;
    private final Clock clock;
    private final MemberProperties properties;
    private final ProfileImageCleanupRepository cleanup;
    private final ProfileImageStorage storage;

    public MemberProfileService(
            MemberProfileRepository repository,
            @Qualifier("memberClock") Clock clock,
            MemberProperties properties,
            ProfileImageCleanupRepository cleanup,
            ProfileImageStorage storage) {
        this.repository = repository;
        this.clock = clock;
        this.properties = properties;
        this.cleanup = cleanup;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public MyProfileResult getMyProfile(MemberId memberId) {
        MemberProfile profile = repository
                .findById(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND));
        return result(profile, clock.instant());
    }

    @Transactional
    public MyProfileResult updateMyProfile(UpdateMyProfileCommand command) {
        MemberProfile profile = repository
                .findByIdForUpdate(command.memberId())
                .orElseThrow(() -> new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND));
        Nickname nickname = Nickname.of(command.nickname());
        Bio bio = Bio.of(command.bio());
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (repository.isNicknameUnavailable(nickname, command.memberId(), now))
            throw new BusinessException(MemberErrorCode.DUPLICATE_NICKNAME);
        profile.updateProfile(nickname, bio, now);
        repository.update(profile);
        return result(profile, now);
    }

    @Transactional(readOnly = true)
    public PublicProfileResult getPublicProfile(MemberId memberId) {
        MemberProfile profile = repository
                .findById(memberId)
                .filter(MemberProfile::isCompleted)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND));
        return new PublicProfileResult(
                profile.memberId(), profile.nickname().value(), profile.bio().value(), viewUrl(profile));
    }

    @Transactional
    public void createIncompleteProfile(CreateMemberProfileCommand command) {
        if (repository.existsById(command.memberId())) {
            return;
        }
        MemberProfile profile = MemberProfile.create(command.memberId(), command.registeredAt());
        repository.save(profile, clock.instant().truncatedTo(ChronoUnit.MICROS));
    }

    @Transactional
    public void withdraw(MemberId memberId, Instant withdrawnAt) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        repository.findByIdForUpdate(memberId).ifPresent(profile -> {
            if (profile.profileImageKey() != null)
                cleanup.scheduleDeletion(profile.profileImageKey(), memberId, now, now);
            if (profile.isCompleted()) {
                Instant releasedAt =
                        withdrawnAt.plus(properties.nicknameHoldPeriod()).truncatedTo(ChronoUnit.MICROS);
                repository.holdNickname(profile.nickname(), releasedAt);
            }
            repository.delete(memberId);
        });
        cleanup.expediteUploads(memberId, deletionTime(now));
    }

    @Transactional
    public MyProfileResult changeProfileImage(MemberId memberId, ProfileImageUploadKey uploadKey, ProfileImageKey key) {
        MemberProfile profile = repository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND));
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!key.ownedBy(memberId)
                || !uploadKey.ownedBy(memberId)
                || !cleanup.consumeUpload(uploadKey, memberId, now, deletionTime(now)))
            throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        cleanup.delete(key.value());
        profile.changeProfileImage(key, now)
                .ifPresent(previous -> cleanup.scheduleDeletion(previous, memberId, now, now));
        repository.update(profile);
        return result(profile, now);
    }

    @Transactional
    public void removeProfileImage(MemberId memberId) {
        MemberProfile profile = repository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND));
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        profile.removeProfileImage(now).ifPresent(previous -> cleanup.scheduleDeletion(previous, memberId, now, now));
        repository.update(profile);
    }

    private Instant deletionTime(Instant now) {
        return now.plus(properties.profileImage().uploadUrlTtl()).truncatedTo(ChronoUnit.MICROS);
    }

    private MyProfileResult result(MemberProfile profile, Instant now) {
        return MyProfileResult.from(profile, now, viewUrl(profile));
    }

    private URI viewUrl(MemberProfile profile) {
        if (profile.profileImageKey() == null) return null;
        try {
            return storage.presignView(
                    profile.profileImageKey(), properties.profileImage().viewUrlTtl());
        } catch (ProfileImageStorageException exception) {
            throw new BusinessException(MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
        }
    }
}
