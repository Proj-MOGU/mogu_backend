package com.mogu.groupbuy.infrastructure;

import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ParticipationRepositoryAdapter implements ParticipationRepository {
    private final JpaParticipationRepository repository;
    private final EntityManager entityManager;
    private final ParticipationMapper mapper = new ParticipationMapper();
    private final ParticipationEventMapper eventMapper = new ParticipationEventMapper();

    public ParticipationRepositoryAdapter(JpaParticipationRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void save(Participation participation) {
        ParticipationJpaEntity saved = repository.save(mapper.toJpaEntity(participation));
        for (var event : participation.pendingEvents()) {
            // Persist deliberately uses INSERT only; an existing event must never be merged.
            entityManager.persist(eventMapper.toJpaEntity(event));
        }
        entityManager.flush();
        participation.markPersisted(saved.version());
        participation.markEventsPersisted();
    }
}
