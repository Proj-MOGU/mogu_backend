package com.mogu.sanction.infrastructure;

import com.mogu.common.auth.OperatorId;
import com.mogu.sanction.domain.*;

final class LiftMapper {
    LiftJpaEntity toJpaEntity(Lift model) {
        var entity = new LiftJpaEntity();
        entity.id = model.id();
        entity.dispositionId = model.dispositionId();
        entity.operatorId = model.operatorId().value();
        entity.reason = model.reason();
        entity.liftedAt = model.liftedAt();
        return entity;
    }

    Lift toDomain(LiftJpaEntity entity) {
        return Lift.reconstitute(
                entity.id, entity.dispositionId, new OperatorId(entity.operatorId), entity.reason, entity.liftedAt);
    }
}
