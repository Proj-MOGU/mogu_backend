package com.mogu.groupbuy.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.ActorType;
import com.mogu.groupbuy.domain.ParticipationEvent;
import com.mogu.groupbuy.domain.ParticipationEventType;
import com.mogu.groupbuy.domain.ParticipationStatus;
import com.mogu.groupbuy.domain.PaymentState;
import java.util.Arrays;
import java.util.UUID;

final class ParticipationEventMapper {
    ParticipationEvent toDomain(ParticipationEventJpaEntity entity) {
        return new ParticipationEvent(
                entity.id(),
                entity.participationId(),
                new GroupId(entity.groupId()),
                new MemberId(entity.memberId()),
                ParticipationEventType.valueOf(entity.eventType()),
                entity.fromStatus() == null ? null : ParticipationStatus.valueOf(entity.fromStatus()),
                ParticipationStatus.valueOf(entity.toStatus()),
                entity.fromPaymentState() == null ? null : PaymentState.valueOf(entity.fromPaymentState()),
                PaymentState.valueOf(entity.toPaymentState()),
                entity.occurredAt(),
                entity.recordedAt(),
                ActorType.valueOf(entity.actorType()),
                entity.actorId(),
                entity.postId() == null ? null : new PostId(entity.postId()),
                entity.dispositionId(),
                Arrays.asList(entity.reportIds()),
                entity.paymentId(),
                entity.causeEventId(),
                entity.reasonCode(),
                entity.reasonDetail());
    }

    ParticipationEventJpaEntity toJpaEntity(ParticipationEvent domain) {
        return new ParticipationEventJpaEntity(
                domain.id(),
                domain.participationId(),
                domain.groupId().value(),
                domain.memberId().value(),
                domain.type().name(),
                domain.fromStatus() == null ? null : domain.fromStatus().name(),
                domain.toStatus().name(),
                domain.fromPaymentState() == null
                        ? null
                        : domain.fromPaymentState().name(),
                domain.toPaymentState().name(),
                domain.occurredAt(),
                domain.recordedAt(),
                domain.actorType().name(),
                domain.actorId(),
                domain.postId() == null ? null : domain.postId().value(),
                domain.dispositionId(),
                domain.reportIds().toArray(UUID[]::new),
                domain.paymentId(),
                domain.causeEventId(),
                domain.reasonCode(),
                domain.reasonDetail());
    }
}
