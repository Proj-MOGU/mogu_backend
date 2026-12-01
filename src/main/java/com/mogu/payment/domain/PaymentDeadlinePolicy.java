package com.mogu.payment.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

public final class PaymentDeadlinePolicy {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final Duration delivery;
    private final Duration groupPurchase;
    private final Duration subscription;

    public PaymentDeadlinePolicy(Duration delivery, Duration groupPurchase, Duration subscription) {
        this.delivery = positive(delivery);
        this.groupPurchase = positive(groupPurchase);
        this.subscription = positive(subscription);
    }

    public static PaymentDeadlinePolicy defaults() {
        return new PaymentDeadlinePolicy(Duration.ofMinutes(30), Duration.ofHours(24), Duration.ofDays(3));
    }

    public Instant deadlineFor(GroupType type, Instant requestedAt, LocalDate cycleDate) {
        Objects.requireNonNull(requestedAt, "requestedAt");
        return type == GroupType.SUBSCRIPTION
                ? Objects.requireNonNull(cycleDate, "cycleDate")
                        .atStartOfDay(SEOUL)
                        .toInstant()
                        .plus(durationFor(type))
                : requestedAt.plus(durationFor(type));
    }

    public Duration durationFor(GroupType type) {
        return switch (type) {
            case DELIVERY -> delivery;
            case GROUP_PURCHASE -> groupPurchase;
            case SUBSCRIPTION -> subscription;
        };
    }

    private static Duration positive(Duration duration) {
        if (duration == null || duration.isZero() || duration.isNegative())
            throw new IllegalArgumentException("duration must be positive");
        return duration;
    }
}
