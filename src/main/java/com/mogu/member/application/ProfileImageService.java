package com.mogu.member.application;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.member.domain.MemberErrorCode;
import com.mogu.member.domain.MemberProfileRepository;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileImageService {
    private final MemberProfileRepository profiles;
    private final ProfileImageCleanupRepository cleanup;
    private final ProfileImageStorage storage;
    private final MemberProfileService profileService;
    private final MemberProperties properties;
    private final Clock clock;
    private final ProfileImageCleanupService cleanupService;

    public ProfileImageService(
            MemberProfileRepository profiles,
            ProfileImageCleanupRepository cleanup,
            ProfileImageStorage storage,
            MemberProfileService profileService,
            MemberProperties properties,
            @Qualifier("memberClock") Clock clock,
            ProfileImageCleanupService cleanupService) {
        this.profiles = profiles;
        this.cleanup = cleanup;
        this.storage = storage;
        this.profileService = profileService;
        this.properties = properties;
        this.clock = clock;
        this.cleanupService = cleanupService;
    }

    @Transactional
    public ProfileImageUploadResult issueUploadUrl(MemberId memberId, String contentType, long contentLength) {
        if (!profiles.existsById(memberId)) throw new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND);
        ProfileImageType type = ProfileImageType.fromContentType(contentType)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE));
        if (contentLength < 1
                || contentLength > properties.profileImage().maxSize().toBytes())
            throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        ProfileImageUploadKey key = ProfileImageUploadKey.issue(memberId, type);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        cleanup.registerUpload(
                key,
                memberId,
                now.plus(properties.profileImage().unconfirmedRetention()).truncatedTo(ChronoUnit.MICROS),
                now);
        try {
            var upload = storage.presignUpload(
                    key, type, contentLength, properties.profileImage().uploadUrlTtl());
            return new ProfileImageUploadResult(key.value(), upload.url(), upload.headers(), upload.expiresAt());
        } catch (ProfileImageStorageException exception) {
            throw new BusinessException(MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
        }
    }

    public MyProfileResult confirm(MemberId memberId, String objectKey) {
        ProfileImageUploadKey uploadKey = ProfileImageUploadKey.parse(objectKey);
        if (!uploadKey.ownedBy(memberId)) throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        ProfileImageKey key = ProfileImageKey.issue(memberId, uploadKey.type());
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        cleanupService.registerCopy(
                key,
                memberId,
                now.plus(properties.profileImage().unconfirmedRetention()).truncatedTo(ChronoUnit.MICROS),
                now);
        ProfileImageStorage.StoredImage image;
        try {
            if (!storage.copy(uploadKey, key)) throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
            image = storage.inspect(key, 12)
                    .orElseThrow(() -> new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE));
        } catch (ProfileImageStorageException exception) {
            throw new BusinessException(MemberErrorCode.PROFILE_IMAGE_STORAGE_UNAVAILABLE);
        }
        if (image.size() < 1
                || image.size() > properties.profileImage().maxSize().toBytes()
                || ProfileImageType.fromContentType(image.contentType())
                        .filter(type -> type == key.type())
                        .isEmpty()
                || !key.type().matchesSignature(image.head()))
            throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        return profileService.changeProfileImage(memberId, uploadKey, key);
    }

    public void remove(MemberId memberId) {
        profileService.removeProfileImage(memberId);
    }
}
