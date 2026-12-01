package com.mogu.sanction.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

public record LoginBlock(boolean permanentlyBanned, Instant until) {
    public LoginBlock {
        if (until != null) until = until.truncatedTo(ChronoUnit.MICROS);
        if (permanentlyBanned && until != null)
            throw new com.mogu.common.error.BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
    }

    public static LoginBlock permanent() {
        return new LoginBlock(true, null);
    }

    public static LoginBlock none() {
        return new LoginBlock(false, null);
    }

    public static LoginBlock untilOrNone(Instant until, Instant now) {
        Instant time = now.truncatedTo(ChronoUnit.MICROS);
        return until != null && until.truncatedTo(ChronoUnit.MICROS).isAfter(time)
                ? new LoginBlock(false, until)
                : none();
    }
}
