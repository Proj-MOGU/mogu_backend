package com.mogu.payment.domain;

import java.util.UUID;

public record PaymentAttemptId(UUID value) {
    public PaymentAttemptId {
        if (value == null) throw new IllegalArgumentException("paymentAttemptId is required");
    }

    public static PaymentAttemptId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("paymentAttemptId must be a UUID");
        return new PaymentAttemptId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
