package com.mogu.payment.infrastructure;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

final class PaymentPersistenceTime {
    private PaymentPersistenceTime() {}

    static Instant micros(Instant value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.MICROS);
    }
}
