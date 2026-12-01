package com.mogu.payment.domain;

import java.time.OffsetDateTime;

public sealed interface GatewayConfirmResult {
    record Approved(String paymentKey, String orderId, long totalAmount, OffsetDateTime approvedAt)
            implements GatewayConfirmResult {}

    record Declined(String code) implements GatewayConfirmResult {}

    record Rejected(String code) implements GatewayConfirmResult {}

    record Unknown(String reason) implements GatewayConfirmResult {}
}
