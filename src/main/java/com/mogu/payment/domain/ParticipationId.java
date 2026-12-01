package com.mogu.payment.domain;

import java.util.UUID;

public record ParticipationId(UUID value) {
    public ParticipationId {
        if (value == null) throw new IllegalArgumentException("participationId is required");
    }

    public static ParticipationId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("participationId must be a UUID");
        return new ParticipationId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
