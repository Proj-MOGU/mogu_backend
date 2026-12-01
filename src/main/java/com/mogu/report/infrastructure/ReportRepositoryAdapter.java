package com.mogu.report.infrastructure;

import com.mogu.report.domain.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepositoryAdapter implements ReportRepository {
    private final EntityManager em;
    private final JpaReportRepository repository;
    private final ReportMapper mapper = new ReportMapper();

    public ReportRepositoryAdapter(EntityManager em, JpaReportRepository repository) {
        this.em = em;
        this.repository = repository;
    }

    @Override
    public void save(Report model) {
        em.persist(mapper.toJpaEntity(model));
        em.flush();
    }

    @Override
    public Optional<Report> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Report> findAllByIds(Collection<UUID> ids) {
        return repository.findAllByIdIn(ids).stream().map(mapper::toDomain).toList();
    }
}
