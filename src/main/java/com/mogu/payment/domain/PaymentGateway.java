package com.mogu.payment.domain;

import java.util.UUID;

/** PG 응답을 확정된 결과와 확인이 필요한 결과로 구분한다. null 인자만 예외를 허용한다. */
public interface PaymentGateway {
    GatewayConfirmResult confirm(String paymentKey, PaymentAttemptId orderId, Amount amount);

    GatewayInquiryResult findByOrderId(PaymentAttemptId orderId);

    GatewayCancelResult cancel(String paymentKey, UUID idempotencyKey, String cancelReason);
}
