package com.mogu.report.infrastructure;

import com.mogu.common.error.BusinessException;
import com.mogu.report.domain.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class ReportDecisionRepositoryAdapter implements ReportDecisionRepository {
    private final EntityManager em;
    private final JpaReportDecisionRepository repository;
    private final ReportDecisionMapper mapper = new ReportDecisionMapper();

    public ReportDecisionRepositoryAdapter(EntityManager em, JpaReportDecisionRepository repository) {
        this.em = em;
        this.repository = repository;
    }

    @Override
    public void save(ReportDecision model) {
        try {
            em.persist(mapper.toJpaEntity(model));
            em.flush();
        } catch (RuntimeException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && "uq_report_decision_report".equals(violation.getConstraintName()))
                    throw new BusinessException(ReportErrorCode.REPORT_ALREADY_DECIDED);
            }
            throw failure;
        }
    }

    @Override
    public boolean existsByReportId(UUID reportId) {
        return repository.existsByReportId(reportId);
    }
}
