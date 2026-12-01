package com.mogu.report.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.report.domain.*;
import com.mogu.report.domain.ReasonCode;

final class ReportMapper {
    ReportJpaEntity toJpaEntity(Report model) {
        var entity = new ReportJpaEntity();
        entity.id = model.id();
        entity.reporterId = model.reporterId().value();
        entity.targetType = model.targetType().name();
        entity.targetId = model.targetId();
        entity.reportedMemberId = model.reportedMemberId().value();
        entity.reasonCode = model.reasonCode().name();
        entity.detail = model.detail();
        entity.evidenceSnapshot = model.evidenceSnapshot();
        entity.reportedAt = model.reportedAt();
        return entity;
    }

    Report toDomain(ReportJpaEntity entity) {
        return Report.reconstitute(
                entity.id,
                new MemberId(entity.reporterId),
                ReportTargetType.valueOf(entity.targetType),
                entity.targetId,
                new MemberId(entity.reportedMemberId),
                ReasonCode.valueOf(entity.reasonCode),
                entity.detail,
                entity.evidenceSnapshot,
                entity.reportedAt);
    }
}
