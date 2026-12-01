package com.mogu.groupbuy.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.EndReason;
import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationRole;
import com.mogu.groupbuy.domain.ParticipationStatus;
import com.mogu.groupbuy.domain.PaymentState;

final class ParticipationMapper {
    Participation toDomain(ParticipationJpaEntity entity) {
        return Participation.reconstitute(
                entity.id(),
                new GroupId(entity.groupId()),
                new MemberId(entity.memberId()),
                entity.joinedPostId() == null ? null : new PostId(entity.joinedPostId()),
                ParticipationRole.valueOf(entity.role()),
                ParticipationStatus.valueOf(entity.status()),
                PaymentState.valueOf(entity.paymentState()),
                entity.endReason() == null ? null : EndReason.valueOf(entity.endReason()),
                entity.createdAt(),
                entity.version());
    }

    ParticipationJpaEntity toJpaEntity(Participation domain) {
        return new ParticipationJpaEntity(
                domain.id(),
                domain.groupId().value(),
                domain.memberId().value(),
                domain.joinedPostId() == null ? null : domain.joinedPostId().value(),
                domain.role().name(),
                domain.status().name(),
                domain.paymentState().name(),
                domain.endReason() == null ? null : domain.endReason().name(),
                domain.createdAt(),
                domain.version());
    }
}
