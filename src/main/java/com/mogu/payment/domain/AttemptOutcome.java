package com.mogu.payment.domain;

public enum AttemptOutcome {
    ALREADY_RECORDED,
    REQUEST_SUCCEEDED,
    LATE_SUCCESS_REFUND_REQUIRED,
    REQUEST_EXPIRED,
    ATTEMPT_RECORDED
}
