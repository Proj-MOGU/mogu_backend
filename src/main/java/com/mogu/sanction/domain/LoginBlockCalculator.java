package com.mogu.sanction.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;

public final class LoginBlockCalculator {
    private LoginBlockCalculator() {}

    public static LoginBlock calculate(Collection<Disposition> unlifted, Instant now) {
        Instant time = now.truncatedTo(ChronoUnit.MICROS);
        if (unlifted.stream().anyMatch(d -> d.type() == DispositionType.PERMANENT_BAN)) return LoginBlock.permanent();
        return unlifted.stream()
                .filter(d -> d.type() == DispositionType.SUSPENSION)
                .map(Disposition::endsAt)
                .filter(end -> end.isAfter(time))
                .max(Instant::compareTo)
                .map(end -> new LoginBlock(false, end))
                .orElseGet(LoginBlock::none);
    }

    public static boolean changed(MemberSanctionState previous, LoginBlock next, Instant now) {
        return !previous.effectiveBlock(now).equals(next);
    }
}
