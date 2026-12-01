package com.mogu.report.application;

import com.mogu.report.domain.PendingReport;
import java.util.List;

public record PendingReportPageResult(List<PendingReport> items, int page, int size, boolean hasNext) {
    public PendingReportPageResult {
        items = List.copyOf(items);
    }
}
