package com.mogu.report.infrastructure;

import com.mogu.common.auth.OperatorId;
import com.mogu.report.domain.*;

final class ReportDecisionMapper {
    ReportDecisionJpaEntity toJpaEntity(ReportDecision model) {
        var entity = new ReportDecisionJpaEntity();
        entity.id = model.id();
        entity.reportId = model.reportId();
        entity.result = model.result().name();
        entity.dispositionId = model.dispositionId();
        entity.operatorId = model.operatorId().value();
        entity.reason = model.reason();
        entity.decidedAt = model.decidedAt();
        return entity;
    }

    ReportDecision toDomain(ReportDecisionJpaEntity entity) {
        return ReportDecision.reconstitute(
                entity.id,
                entity.reportId,
                ReportDecisionResult.valueOf(entity.result),
                entity.dispositionId,
                new OperatorId(entity.operatorId),
                entity.reason,
                entity.decidedAt);
    }
}
