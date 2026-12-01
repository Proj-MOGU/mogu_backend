package com.mogu.payment.domain;

public enum ExpiryOutcome {
    NOT_DUE,
    WAITING_FOR_ATTEMPT,
    REOPENED,
    EXPIRED
}
