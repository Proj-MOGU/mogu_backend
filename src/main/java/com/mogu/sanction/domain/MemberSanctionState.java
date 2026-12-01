package com.mogu.sanction.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public final class MemberSanctionState {
    private final MemberId memberId;
    private final Instant loginBlockedUntil;
    private final boolean permanentlyBanned;
    private final Instant updatedAt;

    private MemberSanctionState(
            MemberId memberId, Instant loginBlockedUntil, boolean permanentlyBanned, Instant updatedAt) {
        this.memberId = memberId;
        this.loginBlockedUntil = loginBlockedUntil == null ? null : loginBlockedUntil.truncatedTo(ChronoUnit.MICROS);
        this.permanentlyBanned = permanentlyBanned;
        this.updatedAt = updatedAt == null ? null : updatedAt.truncatedTo(ChronoUnit.MICROS);
    }

    public static MemberSanctionState reconstitute(
            MemberId memberId, Instant loginBlockedUntil, boolean permanentlyBanned, Instant updatedAt) {
        return new MemberSanctionState(memberId, loginBlockedUntil, permanentlyBanned, updatedAt);
    }

    public MemberId memberId() {
        return memberId;
    }

    public Instant loginBlockedUntil() {
        return loginBlockedUntil;
    }

    public boolean permanentlyBanned() {
        return permanentlyBanned;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public LoginBlock effectiveBlock(Instant now) {
        return permanentlyBanned ? LoginBlock.permanent() : LoginBlock.untilOrNone(loginBlockedUntil, now);
    }

    public MemberSanctionState withBlock(LoginBlock block, Instant now) {
        return new MemberSanctionState(memberId, block.until(), block.permanentlyBanned(), now);
    }
}
