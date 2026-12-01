package com.mogu.payment.domain;

public enum PaymentHistoryEvent {
    REQUEST_OPENED,
    REQUEST_FINALIZED,
    ATTEMPT_STARTED,
    ATTEMPT_RESULT_RECORDED,
    CLOSE_REQUESTED,
    REQUEST_REOPENED
}
