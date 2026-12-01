package com.mogu.report.application;

import com.mogu.common.error.*;
import com.mogu.report.domain.*;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportQueryService {
    private final ReportQueryRepository repository;

    public ReportQueryService(ReportQueryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PendingReportPageResult findPending(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        var rows = repository.findPending((long) page * size, size + 1);
        return new PendingReportPageResult(
                rows.subList(0, Math.min(size, rows.size())), page, size, rows.size() > size);
    }

    @Transactional(readOnly = true)
    public ReportDetail getDetail(UUID reportId) {
        return repository
                .findDetailById(reportId)
                .orElseThrow(() -> new BusinessException(ReportErrorCode.REPORT_NOT_FOUND));
    }
}
