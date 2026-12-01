package com.mogu.common.post;

import java.util.UUID;

public record PostId(UUID value) {
    public PostId {
        if (value == null) throw new IllegalArgumentException("postId is required");
    }

    public static PostId newId() {
        return new PostId(UUID.randomUUID());
    }

    public static PostId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("postId must be a UUID");
        return new PostId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
