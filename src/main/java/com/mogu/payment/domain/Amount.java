package com.mogu.payment.domain;

public record Amount(long value) {
    public Amount {
        if (value <= 0) throw new IllegalArgumentException("amount must be positive");
    }
}
