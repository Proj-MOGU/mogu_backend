package com.mogu.report.infrastructure;

import java.util.*;
import org.springframework.data.repository.Repository;

interface JpaReportRepository extends Repository<ReportJpaEntity, UUID> {
    Optional<ReportJpaEntity> findById(UUID id);

    List<ReportJpaEntity> findAllByIdIn(Collection<UUID> ids);
}
