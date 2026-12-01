package com.mogu.report.application;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.ChatMessageReportDismissed;
import com.mogu.report.domain.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportDismissalService {
    private final ReportRepository reports;
    private final ReportDecisionRepository decisions;
    private final OperatorIdentity identity;
    private final ApplicationEventPublisher events;

    public ReportDismissalService(
            ReportRepository reports,
            ReportDecisionRepository decisions,
            OperatorIdentity identity,
            ApplicationEventPublisher events) {
        this.reports = reports;
        this.decisions = decisions;
        this.identity = identity;
        this.events = events;
    }

    @Transactional
    public List<UUID> dismiss(DismissReportsCommand command) {
        if (command == null) throw new BusinessException(ReportErrorCode.REPORT_INVALID_INPUT);
        List<UUID> ids = command.reportIds();
        if (ids == null
                || ids.isEmpty()
                || ids.size() > 100
                || ids.contains(null)
                || new HashSet<>(ids).size() != ids.size())
            throw new BusinessException(ReportErrorCode.REPORT_INVALID_REPORT_IDS);
        if (command.reason() == null
                || command.reason().isBlank()
                || command.reason().length() > 1000) throw new BusinessException(ReportErrorCode.REPORT_INVALID_REASON);
        if (command.operatorId() == null) throw new BusinessException(ReportErrorCode.REPORT_INVALID_INPUT);
        List<Report> evidence = reports.findAllByIds(ids);
        if (evidence.size() != ids.size()) throw new BusinessException(ReportErrorCode.REPORT_NOT_FOUND);
        if (ids.stream().anyMatch(decisions::existsByReportId))
            throw new BusinessException(ReportErrorCode.REPORT_ALREADY_DECIDED);
        for (Report report : evidence) {
            if (identity.isSameMember(command.operatorId(), report.reporterId())
                    || identity.isSameMember(command.operatorId(), report.reportedMemberId()))
                throw new BusinessException(ReportErrorCode.REPORT_OPERATOR_CONFLICT_OF_INTEREST);
        }
        Instant now = Instant.now();
        // 모든 판단 INSERT가 성공한 뒤 같은 트랜잭션에서 종료 이벤트를 발행한다.
        for (Report report : evidence)
            decisions.save(ReportDecision.dismiss(report.id(), command.operatorId(), command.reason(), now));
        for (Report report : evidence) {
            if (report.targetType() == ReportTargetType.CHAT_MESSAGE)
                events.publishEvent(
                        new ChatMessageReportDismissed(report.id(), report.targetId(), report.reporterId()));
        }
        return List.copyOf(ids);
    }
}
