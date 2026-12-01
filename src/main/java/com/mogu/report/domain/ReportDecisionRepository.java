package com.mogu.report.domain;

import java.util.*;

public interface ReportDecisionRepository {
    void save(ReportDecision decision);

    boolean existsByReportId(UUID reportId);
}
