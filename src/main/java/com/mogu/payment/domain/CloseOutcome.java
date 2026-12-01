package com.mogu.payment.domain;

public enum CloseOutcome {
    ALREADY_FINAL,
    ALREADY_REQUESTED,
    EXPIRED,
    PENDING_ATTEMPT
}
