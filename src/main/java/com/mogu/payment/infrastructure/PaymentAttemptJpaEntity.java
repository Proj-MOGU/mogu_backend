package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.PaymentAttemptStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pay_payment_attempt")
public class PaymentAttemptJpaEntity {
    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "amount")
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", columnDefinition = "text")
    private PaymentAttemptStatus status;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected PaymentAttemptJpaEntity() {}

    PaymentAttemptJpaEntity(
            UUID id, UUID requestId, long amount, PaymentAttemptStatus status, Instant createdAt, Instant resolvedAt) {
        this.id = id;
        this.requestId = requestId;
        this.amount = amount;
        this.status = status;
        this.createdAt = createdAt;
        this.resolvedAt = resolvedAt;
    }

    void copyState(PaymentAttemptJpaEntity source) {
        this.requestId = source.requestId;
        this.amount = source.amount;
        this.status = source.status;
        this.createdAt = source.createdAt;
        this.resolvedAt = source.resolvedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public long getAmount() {
        return amount;
    }

    public PaymentAttemptStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
