package com.mogu.payment.domain;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PaymentErrorCode implements ErrorCode {
    DEADLINE_PASSED("결제 기한이 지났습니다."),
    ATTEMPT_IN_PROGRESS("진행 중인 결제 시도가 있습니다."),
    REQUEST_FINALIZED("이미 끝난 결제 요청입니다."),
    REQUEST_CLOSING("닫기 요청된 결제 요청입니다."),
    INVALID_ATTEMPT_TRANSITION("허용되지 않는 결제 시도 상태 전이입니다.");
    private final String message;

    PaymentErrorCode(String message) {
        this.message = message;
    }

    @Override
    public String code() {
        return "PAYMENT_" + name();
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.CONFLICT;
    }

    @Override
    public String message() {
        return message;
    }
}
