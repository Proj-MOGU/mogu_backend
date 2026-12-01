package com.mogu.sanction.application;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

@Component
public class SanctionTimeProvider {
    private final Clock clock;

    public SanctionTimeProvider() {
        this(Clock.systemUTC());
    }

    public SanctionTimeProvider(Clock clock) {
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
