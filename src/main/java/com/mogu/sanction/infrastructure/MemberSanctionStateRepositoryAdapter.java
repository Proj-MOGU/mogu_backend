package com.mogu.sanction.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.sanction.domain.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class MemberSanctionStateRepositoryAdapter implements MemberSanctionStateRepository {
    private final EntityManager em;
    private final JpaMemberSanctionStateRepository repository;
    private final MemberSanctionStateMapper mapper = new MemberSanctionStateMapper();

    public MemberSanctionStateRepositoryAdapter(EntityManager em, JpaMemberSanctionStateRepository repository) {
        this.em = em;
        this.repository = repository;
    }

    @Override
    public MemberSanctionState lock(MemberId memberId, Instant now) {
        em.createNativeQuery(
                        "INSERT INTO sanction_member_state (member_id, login_blocked_until, permanently_banned, updated_at) VALUES (:id, NULL, false, :now) ON CONFLICT (member_id) DO NOTHING")
                .setParameter("id", memberId.value())
                .setParameter("now", now)
                .executeUpdate();
        var entity = em.find(MemberSanctionStateJpaEntity.class, memberId.value(), LockModeType.PESSIMISTIC_WRITE);
        em.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return mapper.toDomain(entity);
    }

    @Override
    public void save(MemberSanctionState state) {
        var entity =
                em.find(MemberSanctionStateJpaEntity.class, state.memberId().value());
        entity.loginBlockedUntil = state.loginBlockedUntil();
        entity.permanentlyBanned = state.permanentlyBanned();
        entity.updatedAt = state.updatedAt();
    }
}
