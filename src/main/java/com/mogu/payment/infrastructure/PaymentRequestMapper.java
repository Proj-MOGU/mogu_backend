package com.mogu.payment.infrastructure;

import static com.mogu.payment.infrastructure.PaymentPersistenceTime.micros;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.payment.domain.Amount;
import com.mogu.payment.domain.ParticipationId;
import com.mogu.payment.domain.PaymentAttempt;
import com.mogu.payment.domain.PaymentAttemptId;
import com.mogu.payment.domain.PaymentRequest;
import com.mogu.payment.domain.PaymentRequestId;

public final class PaymentRequestMapper {
    public PaymentRequest toDomain(PaymentRequestJpaEntity entity) {
        return PaymentRequest.reconstitute(
                new PaymentRequestId(entity.getId()),
                entity.getKind(),
                entity.getGroupType(),
                new GroupId(entity.getGroupId()),
                entity.getPostId() == null ? null : new PostId(entity.getPostId()),
                new ParticipationId(entity.getParticipationId()),
                new MemberId(entity.getMemberId()),
                entity.getSourceEventId(),
                entity.getCycleDate(),
                entity.getOriginalRequestId() == null ? null : new PaymentRequestId(entity.getOriginalRequestId()),
                new Amount(entity.getAmount()),
                entity.getDeadline(),
                entity.getStatus(),
                entity.getExpiryReason(),
                entity.getCloseReason(),
                entity.isReopened(),
                entity.getCreatedAt(),
                entity.getFinalizedAt(),
                entity.isRefundRequired(),
                entity.getVersion(),
                entity.getAttempts().stream().map(this::toDomain).toList());
    }

    public PaymentRequestJpaEntity toJpaEntity(PaymentRequest request) {
        PaymentRequestJpaEntity entity = new PaymentRequestJpaEntity(
                request.id().value(),
                request.kind(),
                request.groupType(),
                request.groupId().value(),
                request.postId() == null ? null : request.postId().value(),
                request.participationId().value(),
                request.memberId().value(),
                request.sourceEventId(),
                request.cycleDate(),
                request.originalRequestId() == null
                        ? null
                        : request.originalRequestId().value(),
                request.amount().value(),
                micros(request.deadline()),
                request.status(),
                request.expiryReason(),
                request.closeReason(),
                request.isReopened(),
                micros(request.createdAt()),
                micros(request.finalizedAt()),
                request.isRefundRequired(),
                request.version());
        entity.setAttempts(request.attempts().stream()
                .map(a -> toJpaEntity(a, request.id()))
                .toList());
        return entity;
    }

    public PaymentAttempt toDomain(PaymentAttemptJpaEntity entity) {
        return PaymentAttempt.reconstitute(
                new PaymentAttemptId(entity.getId()),
                new Amount(entity.getAmount()),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getResolvedAt());
    }

    public PaymentAttemptJpaEntity toJpaEntity(PaymentAttempt attempt, PaymentRequestId requestId) {
        return new PaymentAttemptJpaEntity(
                attempt.id().value(),
                requestId.value(),
                attempt.amount().value(),
                attempt.status(),
                micros(attempt.createdAt()),
                micros(attempt.resolvedAt()));
    }
}
