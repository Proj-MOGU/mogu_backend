package com.mogu.groupbuy.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gb_participation")
public class ParticipationJpaEntity {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "joined_post_id", nullable = true)
    private UUID joinedPostId;

    @Column(name = "role", nullable = false)
    private String role;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "payment_state", nullable = false)
    private String paymentState;

    @Column(name = "end_reason", nullable = true)
    private String endReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected ParticipationJpaEntity() {}

    ParticipationJpaEntity(
            UUID id,
            UUID groupId,
            UUID memberId,
            UUID joinedPostId,
            String role,
            String status,
            String paymentState,
            String endReason,
            Instant createdAt,
            Long version) {
        this.id = id;
        this.groupId = groupId;
        this.memberId = memberId;
        this.joinedPostId = joinedPostId;
        this.role = role;
        this.status = status;
        this.paymentState = paymentState;
        this.endReason = endReason;
        this.createdAt = createdAt;
        this.version = version;
    }

    public UUID id() {
        return id;
    }

    public UUID groupId() {
        return groupId;
    }

    public UUID memberId() {
        return memberId;
    }

    public UUID joinedPostId() {
        return joinedPostId;
    }

    public String role() {
        return role;
    }

    public String status() {
        return status;
    }

    public String paymentState() {
        return paymentState;
    }

    public String endReason() {
        return endReason;
    }

    public Long version() {
        return version;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
