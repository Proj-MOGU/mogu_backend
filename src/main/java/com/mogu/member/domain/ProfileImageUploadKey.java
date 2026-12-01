package com.mogu.member.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.util.UUID;
import java.util.regex.Pattern;

public record ProfileImageUploadKey(String value) {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Pattern FORMAT =
            Pattern.compile("member/upload/" + UUID_PATTERN + "/" + UUID_PATTERN + "\\.(jpg|png|webp)");

    public ProfileImageUploadKey {
        if (value == null || value.length() > 200 || !FORMAT.matcher(value).matches())
            throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
    }

    public static ProfileImageUploadKey issue(MemberId memberId, ProfileImageType type) {
        return new ProfileImageUploadKey(
                "member/upload/" + memberId.value() + "/" + UUID.randomUUID() + "." + type.extension());
    }

    public static ProfileImageUploadKey parse(String value) {
        return new ProfileImageUploadKey(value);
    }

    public boolean ownedBy(MemberId memberId) {
        return value.startsWith("member/upload/" + memberId.value() + "/");
    }

    public ProfileImageType type() {
        for (ProfileImageType type : ProfileImageType.values()) if (value.endsWith("." + type.extension())) return type;
        throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
    }
}
