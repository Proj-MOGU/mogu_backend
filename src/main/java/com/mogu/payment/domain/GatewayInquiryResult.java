package com.mogu.payment.domain;

import java.time.OffsetDateTime;

public sealed interface GatewayInquiryResult {
    record Paid(String paymentKey, String orderId, long totalAmount, long balanceAmount, OffsetDateTime approvedAt)
            implements GatewayInquiryResult {}

    record Canceled(String paymentKey, String orderId, long totalAmount, long balanceAmount)
            implements GatewayInquiryResult {}

    record NotPaid(String status) implements GatewayInquiryResult {}

    record NotFound() implements GatewayInquiryResult {}

    record Unknown(String reason) implements GatewayInquiryResult {}
}
