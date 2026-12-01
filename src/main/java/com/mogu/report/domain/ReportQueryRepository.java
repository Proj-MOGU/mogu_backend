package com.mogu.report.domain;

import java.util.*;

public interface ReportQueryRepository {
    List<PendingReport> findPending(long offset, int limit);

    Optional<ReportDetail> findDetailById(UUID reportId);
}
