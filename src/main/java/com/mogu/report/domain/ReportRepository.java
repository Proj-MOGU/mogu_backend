package com.mogu.report.domain;

import java.util.*;

public interface ReportRepository {
    void save(Report report);

    Optional<Report> findById(UUID id);

    List<Report> findAllByIds(Collection<UUID> ids);
}
