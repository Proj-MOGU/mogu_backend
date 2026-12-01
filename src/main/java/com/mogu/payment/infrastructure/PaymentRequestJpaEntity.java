package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.CloseReason;
import com.mogu.payment.domain.ExpiryReason;
import com.mogu.payment.domain.GroupType;
import com.mogu.payment.domain.PaymentRequestKind;
import com.mogu.payment.domain.PaymentRequestStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "pay_payment_request")
public class PaymentRequestJpaEntity {
    @Id
    @Column(name = "id")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", columnDefinition = "text")
    private PaymentRequestKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "group_type", columnDefinition = "text")
    private GroupType groupType;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "post_id")
    private UUID postId;

    @Column(name = "participation_id")
    private UUID participationId;

    @Column(name = "member_id")
    private UUID memberId;

    @Column(name = "source_event_id")
    private UUID sourceEventId;

    @Column(name = "cycle_date")
    private LocalDate cycleDate;

    @Column(name = "original_request_id")
    private UUID originalRequestId;

    @Column(name = "amount")
    private long amount;

    @Column(name = "deadline")
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", columnDefinition = "text")
    private PaymentRequestStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "expiry_reason", columnDefinition = "text")
    private ExpiryReason expiryReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "close_reason", columnDefinition = "text")
    private CloseReason closeReason;

    @Column(name = "reopened")
    private boolean reopened;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "finalized_at")
    private Instant finalizedAt;

    @Column(name = "refund_required")
    private boolean refundRequired;

    @Column(name = "version")
    private long version;

    protected PaymentRequestJpaEntity() {}

    PaymentRequestJpaEntity(
            UUID id,
            PaymentRequestKind kind,
            GroupType groupType,
            UUID groupId,
            UUID postId,
            UUID participationId,
            UUID memberId,
            UUID sourceEventId,
            LocalDate cycleDate,
            UUID originalRequestId,
            long amount,
            Instant deadline,
            PaymentRequestStatus status,
            ExpiryReason expiryReason,
            CloseReason closeReason,
            boolean reopened,
            Instant createdAt,
            Instant finalizedAt,
            boolean refundRequired,
            long version) {
        this.id = id;
        this.kind = kind;
        this.groupType = groupType;
        this.groupId = groupId;
        this.postId = postId;
        this.participationId = participationId;
        this.memberId = memberId;
        this.sourceEventId = sourceEventId;
        this.cycleDate = cycleDate;
        this.originalRequestId = originalRequestId;
        this.amount = amount;
        this.deadline = deadline;
        this.status = status;
        this.expiryReason = expiryReason;
        this.closeReason = closeReason;
        this.reopened = reopened;
        this.createdAt = createdAt;
        this.finalizedAt = finalizedAt;
        this.refundRequired = refundRequired;
        this.version = version;
    }

    public long getVersion() {
        return version;
    }

    public UUID getId() {
        return id;
    }

    public PaymentRequestKind getKind() {
        return kind;
    }

    public GroupType getGroupType() {
        return groupType;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public UUID getPostId() {
        return postId;
    }

    public UUID getParticipationId() {
        return participationId;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public UUID getSourceEventId() {
        return sourceEventId;
    }

    public LocalDate getCycleDate() {
        return cycleDate;
    }

    public UUID getOriginalRequestId() {
        return originalRequestId;
    }

    public long getAmount() {
        return amount;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public PaymentRequestStatus getStatus() {
        return status;
    }

    public ExpiryReason getExpiryReason() {
        return expiryReason;
    }

    public CloseReason getCloseReason() {
        return closeReason;
    }

    public boolean isReopened() {
        return reopened;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getFinalizedAt() {
        return finalizedAt;
    }

    public boolean isRefundRequired() {
        return refundRequired;
    }

    @OneToMany(fetch = FetchType.LAZY, cascade = CascadeType.REFRESH)
    @JoinColumn(name = "request_id", insertable = false, updatable = false)
    @OrderBy("createdAt, id")
    private List<PaymentAttemptJpaEntity> attempts = new ArrayList<>();

    public List<PaymentAttemptJpaEntity> getAttempts() {
        return List.copyOf(attempts);
    }

    void addAttempt(PaymentAttemptJpaEntity attempt) {
        attempts.add(attempt);
    }

    void setAttempts(List<PaymentAttemptJpaEntity> attempts) {
        this.attempts = new ArrayList<>(attempts);
    }
}
