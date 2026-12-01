package com.mogu.common.auth;

import java.util.UUID;

/**
 * 운영 권한을 가진 회원의 운영자 식별자다. {@link MemberId}와 값이 다르다.
 * 처분 기록·응답에는 이 값만 남긴다.
 */
public record OperatorId(UUID value) {
    public OperatorId {
        if (value == null) throw new IllegalArgumentException("operatorId is required");
    }

    public static OperatorId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("operatorId must be a UUID");
        return new OperatorId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
