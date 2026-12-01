package com.mogu.sanction.infrastructure;

import com.mogu.common.error.BusinessException;
import com.mogu.sanction.domain.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class LiftRepositoryAdapter implements LiftRepository {
    private final EntityManager em;
    private final JpaLiftRepository repository;
    private final LiftMapper mapper = new LiftMapper();

    public LiftRepositoryAdapter(EntityManager em, JpaLiftRepository repository) {
        this.em = em;
        this.repository = repository;
    }

    @Override
    public void save(Lift model) {
        try {
            em.persist(mapper.toJpaEntity(model));
            em.flush();
        } catch (RuntimeException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_sanction_lift_disposition".equals(violation.getConstraintName()))
                    throw new BusinessException(SanctionErrorCode.SANCTION_ALREADY_LIFTED);
            }
            throw failure;
        }
    }

    @Override
    public boolean existsByDispositionId(UUID dispositionId) {
        return repository.existsByDispositionId(dispositionId);
    }
}
