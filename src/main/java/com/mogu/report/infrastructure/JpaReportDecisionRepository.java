package com.mogu.report.infrastructure;

import java.util.*;
import org.springframework.data.repository.Repository;

interface JpaReportDecisionRepository extends Repository<ReportDecisionJpaEntity, UUID> {
    Optional<ReportDecisionJpaEntity> findById(UUID id);

    boolean existsByReportId(UUID reportId);
}
