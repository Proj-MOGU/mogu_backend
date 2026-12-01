package com.mogu.sanction.application;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.*;
import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import java.time.Instant;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SanctionService {
    private final ReportRepository reports;
    private final ReportDecisionRepository decisions;
    private final DispositionRepository dispositions;
    private final LiftRepository lifts;
    private final MemberSanctionStateRepository states;
    private final OperatorReauthentication reauthentication;
    private final OperatorIdentity identity;
    private final SanctionTimeProvider time;
    private final ApplicationEventPublisher events;

    public SanctionService(
            ReportRepository reports,
            ReportDecisionRepository decisions,
            DispositionRepository dispositions,
            LiftRepository lifts,
            MemberSanctionStateRepository states,
            OperatorReauthentication reauthentication,
            OperatorIdentity identity,
            SanctionTimeProvider time,
            ApplicationEventPublisher events) {
        this.reports = reports;
        this.decisions = decisions;
        this.dispositions = dispositions;
        this.lifts = lifts;
        this.states = states;
        this.reauthentication = reauthentication;
        this.identity = identity;
        this.time = time;
        this.events = events;
    }

    @Transactional
    public DispositionResult dispose(DisposeCommand command) {
        validate(command);
        if (command.type() == DispositionType.PERMANENT_BAN)
            reauthentication.confirm(command.operatorId(), command.provider(), command.idToken());
        MemberSanctionState previous = states.lock(command.targetMemberId(), time.now());
        List<Report> evidence = reports.findAllByIds(command.reportIds());
        if (evidence.size() != command.reportIds().size())
            throw new BusinessException(ReportErrorCode.REPORT_NOT_FOUND);
        if (evidence.stream().anyMatch(r -> !r.reportedMemberId().equals(command.targetMemberId())))
            throw new BusinessException(SanctionErrorCode.SANCTION_REPORT_TARGET_MISMATCH);
        if (command.reportIds().stream().anyMatch(decisions::existsByReportId))
            throw new BusinessException(ReportErrorCode.REPORT_ALREADY_DECIDED);
        requireNoConflict(command.operatorId(), command.targetMemberId());
        for (Report report : evidence) requireNoConflict(command.operatorId(), report.reporterId());
        Instant now = time.now();
        Disposition disposition = Disposition.create(
                command.targetMemberId(),
                command.type(),
                command.durationDays(),
                command.reasonCode(),
                command.detail(),
                command.operatorId(),
                now,
                command.reportIds());
        dispositions.save(disposition);
        for (Report report : evidence) {
            decisions.save(
                    ReportDecision.uphold(report.id(), disposition.id(), command.operatorId(), command.detail(), now));
            if (report.targetType() == ReportTargetType.CHAT_MESSAGE)
                events.publishEvent(new ChatMessageReportUpheld(report.id(), report.targetId(), report.reporterId()));
        }
        if (command.type() != DispositionType.WARNING) recalculate(previous, now);
        return new DispositionResult(
                disposition.id(), disposition.type(), disposition.startsAt(), disposition.endsAt());
    }

    @Transactional
    public LiftResult lift(LiftCommand command) {
        if (command == null) throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
        SanctionRules.reason(command.reason());
        SanctionRules.reauthentication(command.provider(), command.idToken());
        if (command.operatorId() == null || command.dispositionId() == null)
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
        reauthentication.confirm(command.operatorId(), command.provider(), command.idToken());
        Disposition disposition = dispositions
                .findById(command.dispositionId())
                .orElseThrow(() -> new BusinessException(SanctionErrorCode.SANCTION_DISPOSITION_NOT_FOUND));
        MemberSanctionState previous = states.lock(disposition.memberId(), time.now());
        Instant now = time.now();
        if (lifts.existsByDispositionId(disposition.id()))
            throw new BusinessException(SanctionErrorCode.SANCTION_ALREADY_LIFTED);
        disposition.requireLiftable(now);
        requireNoConflict(command.operatorId(), disposition.memberId());
        Lift lift = Lift.create(disposition.id(), command.operatorId(), command.reason(), now);
        lifts.save(lift);
        recalculate(previous, now);
        return new LiftResult(lift.id(), lift.dispositionId(), lift.liftedAt());
    }

    private void validate(DisposeCommand command) {
        if (command == null) throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
        SanctionRules.duration(command.type(), command.durationDays());
        SanctionRules.reports(command.reportIds());
        if (command.reasonCode() == null) throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_REASON);
        SanctionRules.reason(command.detail());
        if (command.type() == DispositionType.PERMANENT_BAN)
            SanctionRules.reauthentication(command.provider(), command.idToken());
        if (command.operatorId() == null || command.targetMemberId() == null)
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_INPUT);
    }

    private void requireNoConflict(OperatorId operatorId, MemberId memberId) {
        if (identity.isSameMember(operatorId, memberId))
            throw new BusinessException(SanctionErrorCode.SANCTION_OPERATOR_CONFLICT_OF_INTEREST);
    }

    private void recalculate(MemberSanctionState previous, Instant now) {
        LoginBlock next = LoginBlockCalculator.calculate(dispositions.findUnliftedByMemberId(previous.memberId()), now);
        if (LoginBlockCalculator.changed(previous, next, now)) {
            if (next.permanentlyBanned() || next.until() != null)
                events.publishEvent(new MemberSanctioned(previous.memberId(), next.until()));
            else events.publishEvent(new MemberSanctionLifted(previous.memberId()));
        }
        states.save(previous.withBlock(next, now));
    }
}
