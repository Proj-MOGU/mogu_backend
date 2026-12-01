package com.mogu.member.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("mogu.member")
public record MemberProperties(Duration nicknameHoldPeriod, ProfileImage profileImage) {
    public MemberProperties(Duration nicknameHoldPeriod) {
        this(nicknameHoldPeriod, null);
    }

    @ConstructorBinding
    public MemberProperties {
        nicknameHoldPeriod = nicknameHoldPeriod == null ? Duration.ofDays(30) : nicknameHoldPeriod;
        positive(nicknameHoldPeriod, "nickname-hold-period");
        profileImage = profileImage == null ? new ProfileImage(null, null, null, null, null, null, null) : profileImage;
    }

    private static void positive(Duration value, String name) {
        if (value.isNegative() || value.isZero()) throw new IllegalArgumentException("mogu.member." + name);
    }

    public record ProfileImage(
            DataSize maxSize,
            Duration uploadUrlTtl,
            Duration viewUrlTtl,
            Duration unconfirmedRetention,
            Duration cleanupInterval,
            Integer cleanupBatchSize,
            Boolean cleanupEnabled) {
        public ProfileImage {
            maxSize = maxSize == null ? DataSize.ofMegabytes(5) : maxSize;
            uploadUrlTtl = uploadUrlTtl == null ? Duration.ofMinutes(10) : uploadUrlTtl;
            viewUrlTtl = viewUrlTtl == null ? Duration.ofMinutes(10) : viewUrlTtl;
            unconfirmedRetention = unconfirmedRetention == null ? Duration.ofHours(1) : unconfirmedRetention;
            cleanupInterval = cleanupInterval == null ? Duration.ofMinutes(1) : cleanupInterval;
            cleanupBatchSize = cleanupBatchSize == null ? 50 : cleanupBatchSize;
            cleanupEnabled = cleanupEnabled == null ? true : cleanupEnabled;
            if (maxSize.toBytes() <= 0 || cleanupBatchSize <= 0)
                throw new IllegalArgumentException("mogu.member.profile-image");
            positive(uploadUrlTtl, "profile-image.upload-url-ttl");
            positive(viewUrlTtl, "profile-image.view-url-ttl");
            positive(unconfirmedRetention, "profile-image.unconfirmed-retention");
            positive(cleanupInterval, "profile-image.cleanup-interval");
            if (uploadUrlTtl.compareTo(unconfirmedRetention) >= 0)
                throw new IllegalArgumentException("upload-url-ttl must be shorter than unconfirmed-retention");
        }
    }
}
