package com.mogu.payment.domain;

public sealed interface GatewayCancelResult {
    record Canceled(String paymentKey, long canceledAmount, long balanceAmount) implements GatewayCancelResult {}

    record Rejected(String code) implements GatewayCancelResult {}

    record Unknown(String reason) implements GatewayCancelResult {}
}
