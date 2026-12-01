package com.mogu.payment.domain;

import java.time.Instant;
import java.util.UUID;

public record PaymentHistory(
        UUID id,
        PaymentHistoryTarget targetType,
        UUID targetId,
        PaymentHistoryEvent eventType,
        String previousState,
        String nextState,
        String reason,
        Instant occurredAt) {}
