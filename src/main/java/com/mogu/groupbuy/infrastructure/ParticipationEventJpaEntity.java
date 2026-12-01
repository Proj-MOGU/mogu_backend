package com.mogu.groupbuy.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "gb_participation_event")
@Immutable
public class ParticipationEventJpaEntity {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "participation_id", nullable = false)
    private UUID participationId;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "from_status", nullable = true)
    private String fromStatus;

    @Column(name = "to_status", nullable = false)
    private String toStatus;

    @Column(name = "from_payment_state", nullable = true)
    private String fromPaymentState;

    @Column(name = "to_payment_state", nullable = false)
    private String toPaymentState;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "actor_type", nullable = false)
    private String actorType;

    @Column(name = "actor_id", nullable = true)
    private UUID actorId;

    @Column(name = "post_id", nullable = true)
    private UUID postId;

    @Column(name = "disposition_id", nullable = true)
    private UUID dispositionId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "report_ids", nullable = false, columnDefinition = "uuid[]")
    private UUID[] reportIds;

    @Column(name = "payment_id", nullable = true)
    private UUID paymentId;

    @Column(name = "cause_event_id", nullable = true)
    private UUID causeEventId;

    @Column(name = "reason_code", nullable = true)
    private String reasonCode;

    @Column(name = "reason_detail", nullable = true, columnDefinition = "text")
    private String reasonDetail;

    protected ParticipationEventJpaEntity() {}

    ParticipationEventJpaEntity(
            UUID id,
            UUID participationId,
            UUID groupId,
            UUID memberId,
            String eventType,
            String fromStatus,
            String toStatus,
            String fromPaymentState,
            String toPaymentState,
            Instant occurredAt,
            Instant recordedAt,
            String actorType,
            UUID actorId,
            UUID postId,
            UUID dispositionId,
            UUID[] reportIds,
            UUID paymentId,
            UUID causeEventId,
            String reasonCode,
            String reasonDetail) {
        this.id = id;
        this.participationId = participationId;
        this.groupId = groupId;
        this.memberId = memberId;
        this.eventType = eventType;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.fromPaymentState = fromPaymentState;
        this.toPaymentState = toPaymentState;
        this.occurredAt = occurredAt;
        this.recordedAt = recordedAt;
        this.actorType = actorType;
        this.actorId = actorId;
        this.postId = postId;
        this.dispositionId = dispositionId;
        this.reportIds = reportIds.clone();
        this.paymentId = paymentId;
        this.causeEventId = causeEventId;
        this.reasonCode = reasonCode;
        this.reasonDetail = reasonDetail;
    }

    public UUID id() {
        return id;
    }

    public UUID participationId() {
        return participationId;
    }

    public UUID groupId() {
        return groupId;
    }

    public UUID memberId() {
        return memberId;
    }

    public String eventType() {
        return eventType;
    }

    public String fromStatus() {
        return fromStatus;
    }

    public String toStatus() {
        return toStatus;
    }

    public String fromPaymentState() {
        return fromPaymentState;
    }

    public String toPaymentState() {
        return toPaymentState;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public Instant recordedAt() {
        return recordedAt;
    }

    public String actorType() {
        return actorType;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID postId() {
        return postId;
    }

    public UUID dispositionId() {
        return dispositionId;
    }

    public UUID[] reportIds() {
        return reportIds.clone();
    }

    public UUID paymentId() {
        return paymentId;
    }

    public UUID causeEventId() {
        return causeEventId;
    }

    public String reasonCode() {
        return reasonCode;
    }

    public String reasonDetail() {
        return reasonDetail;
    }
}
