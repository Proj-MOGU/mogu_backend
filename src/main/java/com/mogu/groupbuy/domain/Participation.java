package com.mogu.groupbuy.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class Participation {
    private final UUID id;
    private final GroupId groupId;
    private final MemberId memberId;
    private final PostId joinedPostId;
    private final ParticipationRole role;
    private final ParticipationStatus status;
    private final PaymentState paymentState;
    private final EndReason endReason;
    private final Instant createdAt;
    private Long version;
    private final List<ParticipationEvent> pendingEvents = new ArrayList<>();

    private Participation(
            UUID id,
            GroupId groupId,
            MemberId memberId,
            PostId joinedPostId,
            ParticipationRole role,
            ParticipationStatus status,
            PaymentState paymentState,
            EndReason endReason,
            Instant createdAt,
            Long version) {
        this.id = Objects.requireNonNull(id);
        this.groupId = Objects.requireNonNull(groupId);
        this.memberId = Objects.requireNonNull(memberId);
        this.joinedPostId = joinedPostId;
        this.role = Objects.requireNonNull(role);
        this.status = Objects.requireNonNull(status);
        this.paymentState = Objects.requireNonNull(paymentState);
        if ((role == ParticipationRole.HOST) != (paymentState == PaymentState.NOT_REQUIRED)) {
            throw new IllegalArgumentException("Payment state must match participation role");
        }
        if ((status == ParticipationStatus.ENDED) != (endReason != null)) {
            throw new IllegalArgumentException("End reason must match participation status");
        }
        this.endReason = endReason;
        this.createdAt = Objects.requireNonNull(createdAt).truncatedTo(ChronoUnit.MICROS);
        this.version = version;
    }

    public static Participation joinAsHost(
            UUID id, GroupId groupId, MemberId hostId, PostId postId, Instant occurredAt, Instant recordedAt) {
        Participation participation = new Participation(
                id,
                groupId,
                hostId,
                postId,
                ParticipationRole.HOST,
                ParticipationStatus.ACTIVE,
                PaymentState.NOT_REQUIRED,
                null,
                occurredAt,
                null);
        participation.pendingEvents.add(new ParticipationEvent(
                UUID.randomUUID(),
                id,
                groupId,
                hostId,
                ParticipationEventType.HOST_JOINED,
                null,
                ParticipationStatus.ACTIVE,
                null,
                PaymentState.NOT_REQUIRED,
                occurredAt,
                recordedAt,
                ActorType.DOMAIN_EVENT,
                hostId.value(),
                postId,
                null,
                List.of(),
                null,
                null,
                null,
                null));
        return participation;
    }

    public static Participation reconstitute(
            UUID id,
            GroupId groupId,
            MemberId memberId,
            PostId joinedPostId,
            ParticipationRole role,
            ParticipationStatus status,
            PaymentState paymentState,
            EndReason endReason,
            Instant createdAt,
            Long version) {
        return new Participation(
                id, groupId, memberId, joinedPostId, role, status, paymentState, endReason, createdAt, version);
    }

    public List<ParticipationEvent> pendingEvents() {
        return List.copyOf(pendingEvents);
    }

    /** Called by the repository only after the participation and its pending events have been flushed. */
    public void markEventsPersisted() {
        pendingEvents.clear();
    }

    public UUID id() {
        return id;
    }

    public GroupId groupId() {
        return groupId;
    }

    public MemberId memberId() {
        return memberId;
    }

    public PostId joinedPostId() {
        return joinedPostId;
    }

    public ParticipationRole role() {
        return role;
    }

    public ParticipationStatus status() {
        return status;
    }

    public PaymentState paymentState() {
        return paymentState;
    }

    public EndReason endReason() {
        return endReason;
    }

    public Long version() {
        return version;
    }

    /** Called by the repository after a successful flush. */
    public void markPersisted(Long version) {
        this.version = Objects.requireNonNull(version);
    }

    public Instant createdAt() {
        return createdAt;
    }
}
