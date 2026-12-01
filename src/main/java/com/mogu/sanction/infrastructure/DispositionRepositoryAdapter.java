package com.mogu.sanction.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.sanction.domain.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class DispositionRepositoryAdapter implements DispositionRepository {
    private final EntityManager em;
    private final JpaDispositionRepository repository;
    private final DispositionMapper mapper = new DispositionMapper();

    public DispositionRepositoryAdapter(EntityManager em, JpaDispositionRepository repository) {
        this.em = em;
        this.repository = repository;
    }

    @Override
    public void save(Disposition model) {
        em.persist(mapper.toJpaEntity(model));
        em.flush();
        for (UUID reportId : model.reportIds()) {
            em.createNativeQuery(
                            "INSERT INTO sanction_disposition_report (disposition_id, report_id) VALUES (:dispositionId, :reportId)")
                    .setParameter("dispositionId", model.id())
                    .setParameter("reportId", reportId)
                    .executeUpdate();
        }
    }

    @Override
    public Optional<Disposition> findById(UUID id) {
        return repository.findById(id).map(this::toDomain);
    }

    @Override
    public List<Disposition> findUnliftedByMemberId(MemberId memberId) {
        return repository.findUnliftedByMemberId(memberId.value()).stream()
                .map(this::toDomain)
                .toList();
    }

    private Disposition toDomain(DispositionJpaEntity entity) {
        List<UUID> ids = em.createNativeQuery(
                        "SELECT report_id FROM sanction_disposition_report WHERE disposition_id = :id", UUID.class)
                .setParameter("id", entity.id)
                .getResultList();
        return mapper.toDomain(entity, ids);
    }
}
