package com.mogu.common.groupbuy;

import java.util.UUID;

public record GroupId(UUID value) {
    public GroupId {
        if (value == null) throw new IllegalArgumentException("groupId is required");
    }

    public static GroupId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("groupId must be a UUID");
        return new GroupId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
