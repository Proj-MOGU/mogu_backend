package com.mogu.payment.domain;

import java.util.UUID;

public record PaymentRequestId(UUID value) {
    public PaymentRequestId {
        if (value == null) throw new IllegalArgumentException("paymentRequestId is required");
    }

    public static PaymentRequestId from(String value) {
        if (value == null
                || !value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new IllegalArgumentException("paymentRequestId must be a UUID");
        return new PaymentRequestId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
