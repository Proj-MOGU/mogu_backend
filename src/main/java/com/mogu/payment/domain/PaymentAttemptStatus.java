package com.mogu.payment.domain;

public enum PaymentAttemptStatus {
    REQUESTED,
    SUCCEEDED,
    DECLINED,
    SYSTEM_ERROR,
    UNKNOWN,
    NOT_PAID
}
