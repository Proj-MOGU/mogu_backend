package com.mogu.payment.infrastructure;

import static com.mogu.payment.infrastructure.PaymentPersistenceTime.micros;

import com.mogu.payment.domain.ParticipationClosure;
import com.mogu.payment.domain.ParticipationClosureRepository;
import com.mogu.payment.domain.ParticipationId;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class ParticipationClosureRepositoryAdapter implements ParticipationClosureRepository {
    private final EntityManager entityManager;

    public ParticipationClosureRepositoryAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public boolean record(ParticipationClosure closure) {
        return entityManager
                        .createNativeQuery("""
                            INSERT INTO pay_participation_closure (participation_id, group_id, reason, source_event_id, occurred_at, recorded_at)
                            VALUES (:participationId, :groupId, :reason, :sourceEventId, :occurredAt, CURRENT_TIMESTAMP) ON CONFLICT DO NOTHING
                            """)
                        .setParameter(
                                "participationId", closure.participationId().value())
                        .setParameter("groupId", closure.groupId().value())
                        .setParameter("reason", closure.reason().name())
                        .setParameter("sourceEventId", closure.sourceEventId())
                        .setParameter("occurredAt", micros(closure.occurredAt()))
                        .executeUpdate()
                == 1;
    }

    @Override
    public boolean exists(ParticipationId participationId) {
        return ((Number) entityManager
                                .createNativeQuery(
                                        "SELECT count(*) FROM pay_participation_closure WHERE participation_id = :id")
                                .setParameter("id", participationId.value())
                                .getSingleResult())
                        .longValue()
                > 0;
    }
}
