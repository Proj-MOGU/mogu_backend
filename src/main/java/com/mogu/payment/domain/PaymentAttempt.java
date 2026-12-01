package com.mogu.payment.domain;

import java.time.Instant;

public final class PaymentAttempt {
    private final PaymentAttemptId id;
    private final Amount amount;
    private final PaymentAttemptStatus status;
    private final Instant createdAt;
    private final Instant resolvedAt;

    private PaymentAttempt(
            PaymentAttemptId id, Amount amount, PaymentAttemptStatus status, Instant createdAt, Instant resolvedAt) {
        this.id = id;
        this.amount = amount;
        this.status = status;
        this.createdAt = createdAt;
        this.resolvedAt = resolvedAt;
    }

    static PaymentAttempt requested(PaymentAttemptId id, Amount amount, Instant now) {
        return new PaymentAttempt(id, amount, PaymentAttemptStatus.REQUESTED, now, null);
    }

    public static PaymentAttempt reconstitute(
            PaymentAttemptId id, Amount amount, PaymentAttemptStatus status, Instant createdAt, Instant resolvedAt) {
        return new PaymentAttempt(id, amount, status, createdAt, resolvedAt);
    }

    PaymentAttempt withResult(PaymentAttemptStatus result, Instant now) {
        boolean allowed = status == PaymentAttemptStatus.REQUESTED
                        && (result == PaymentAttemptStatus.SUCCEEDED
                                || result == PaymentAttemptStatus.DECLINED
                                || result == PaymentAttemptStatus.SYSTEM_ERROR
                                || result == PaymentAttemptStatus.UNKNOWN)
                || status == PaymentAttemptStatus.UNKNOWN
                        && (result == PaymentAttemptStatus.SUCCEEDED || result == PaymentAttemptStatus.NOT_PAID);
        if (!allowed) throw new PaymentStateException(PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        return new PaymentAttempt(id, amount, result, createdAt, result == PaymentAttemptStatus.UNKNOWN ? null : now);
    }

    public boolean isInProgress() {
        return status == PaymentAttemptStatus.REQUESTED || status == PaymentAttemptStatus.UNKNOWN;
    }

    public PaymentAttemptId id() {
        return id;
    }

    public Amount amount() {
        return amount;
    }

    public PaymentAttemptStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant resolvedAt() {
        return resolvedAt;
    }
}
