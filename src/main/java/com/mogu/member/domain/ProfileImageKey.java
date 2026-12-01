package com.mogu.member.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.util.UUID;
import java.util.regex.Pattern;

public record ProfileImageKey(String value) {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Pattern FORMAT =
            Pattern.compile("member/profile/" + UUID_PATTERN + "/" + UUID_PATTERN + "\\.(jpg|png|webp)");

    public ProfileImageKey {
        if (value == null || value.isEmpty()) throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
    }

    public static ProfileImageKey issue(MemberId memberId, ProfileImageType type) {
        return new ProfileImageKey(
                "member/profile/" + memberId.value() + "/" + UUID.randomUUID() + "." + type.extension());
    }

    public static ProfileImageKey parse(String value) {
        if (value == null || value.length() > 200 || !FORMAT.matcher(value).matches())
            throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        return new ProfileImageKey(value);
    }

    /** 저장된 키는 현재 입력 형식 정책을 적용하지 않고 복원한다. */
    public static ProfileImageKey reconstitute(String value) {
        return new ProfileImageKey(value);
    }

    public boolean ownedBy(MemberId memberId) {
        return value.startsWith("member/profile/" + memberId.value() + "/");
    }

    public ProfileImageType type() {
        for (ProfileImageType type : ProfileImageType.values()) if (value.endsWith("." + type.extension())) return type;
        throw new BusinessException(MemberErrorCode.INVALID_PROFILE_IMAGE);
    }
}
