package com.mogu.sanction.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.sanction.domain.*;

final class MemberSanctionStateMapper {
    MemberSanctionStateJpaEntity toJpaEntity(MemberSanctionState model) {
        var entity = new MemberSanctionStateJpaEntity();
        entity.memberId = model.memberId().value();
        entity.loginBlockedUntil = model.loginBlockedUntil();
        entity.permanentlyBanned = model.permanentlyBanned();
        entity.updatedAt = model.updatedAt();
        return entity;
    }

    MemberSanctionState toDomain(MemberSanctionStateJpaEntity entity) {
        return MemberSanctionState.reconstitute(
                new MemberId(entity.memberId), entity.loginBlockedUntil, entity.permanentlyBanned, entity.updatedAt);
    }
}
