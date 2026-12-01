package com.mogu.payment.domain;

import com.mogu.common.error.BusinessException;

public class PaymentStateException extends BusinessException {
    public PaymentStateException(PaymentErrorCode errorCode) {
        super(errorCode);
    }
}
