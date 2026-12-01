package com.mogu.sanction.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.report.domain.ReasonCode;
import com.mogu.sanction.domain.*;
import java.util.List;
import java.util.UUID;

final class DispositionMapper {
    DispositionJpaEntity toJpaEntity(Disposition model) {
        var entity = new DispositionJpaEntity();
        entity.id = model.id();
        entity.memberId = model.memberId().value();
        entity.type = model.type().name();
        entity.durationDays = model.durationDays();
        entity.startsAt = model.startsAt();
        entity.endsAt = model.endsAt();
        entity.reasonCode = model.reasonCode().name();
        entity.detail = model.detail();
        entity.operatorId = model.operatorId().value();
        entity.decidedAt = model.decidedAt();
        return entity;
    }

    Disposition toDomain(DispositionJpaEntity entity, List<UUID> reportIds) {
        return Disposition.reconstitute(
                entity.id,
                new MemberId(entity.memberId),
                DispositionType.valueOf(entity.type),
                entity.durationDays,
                entity.startsAt,
                entity.endsAt,
                ReasonCode.valueOf(entity.reasonCode),
                entity.detail,
                new OperatorId(entity.operatorId),
                entity.decidedAt,
                reportIds);
    }
}
