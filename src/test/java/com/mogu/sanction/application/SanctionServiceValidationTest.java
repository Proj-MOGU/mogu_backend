package com.mogu.sanction.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.report.domain.*;
import com.mogu.sanction.domain.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.context.ApplicationEventPublisher;

class SanctionServiceValidationTest {
    private static final OperatorId OPERATOR = new OperatorId(UUID.randomUUID());
    private static final MemberId MEMBER = new MemberId(UUID.randomUUID());
    private static final List<UUID> REPORTS = List.of(UUID.randomUUID());
    private final ReportRepository reports = mock(ReportRepository.class);
    private final ReportDecisionRepository decisions = mock(ReportDecisionRepository.class);
    private final DispositionRepository dispositions = mock(DispositionRepository.class);
    private final LiftRepository lifts = mock(LiftRepository.class);
    private final MemberSanctionStateRepository states = mock(MemberSanctionStateRepository.class);
    private final OperatorReauthentication reauthentication = mock(OperatorReauthentication.class);
    private final OperatorIdentity identity = mock(OperatorIdentity.class);
    private final SanctionTimeProvider time = mock(SanctionTimeProvider.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SanctionService service = new SanctionService(
            reports, decisions, dispositions, lifts, states, reauthentication, identity, time, events);

    private static DisposeCommand command(
            DispositionType type,
            Integer days,
            List<UUID> ids,
            ReasonCode reason,
            String detail,
            String provider,
            String token) {
        return new DisposeCommand(OPERATOR, MEMBER, type, days, ids, reason, detail, provider, token);
    }

    static Stream<Arguments> invalidDisposals() {
        UUID id = UUID.randomUUID();
        return Stream.of(
                Arguments.of(
                        command(DispositionType.SUSPENSION, 2, REPORTS, ReasonCode.FRAUD, "사유", "provider", "token"),
                        SanctionErrorCode.SANCTION_INVALID_DURATION),
                Arguments.of(
                        command(DispositionType.WARNING, null, List.of(), ReasonCode.FRAUD, "사유", null, null),
                        SanctionErrorCode.SANCTION_INVALID_REPORT_IDS),
                Arguments.of(
                        command(DispositionType.WARNING, null, null, ReasonCode.FRAUD, "사유", null, null),
                        SanctionErrorCode.SANCTION_INVALID_REPORT_IDS),
                Arguments.of(
                        command(DispositionType.WARNING, null, List.of(id, id), ReasonCode.FRAUD, "사유", null, null),
                        SanctionErrorCode.SANCTION_INVALID_REPORT_IDS),
                Arguments.of(
                        command(
                                DispositionType.WARNING,
                                null,
                                Arrays.asList(id, null),
                                ReasonCode.FRAUD,
                                "사유",
                                null,
                                null),
                        SanctionErrorCode.SANCTION_INVALID_REPORT_IDS),
                Arguments.of(
                        command(DispositionType.WARNING, null, REPORTS, null, "사유", null, null),
                        SanctionErrorCode.SANCTION_INVALID_REASON),
                Arguments.of(
                        command(DispositionType.WARNING, null, REPORTS, ReasonCode.FRAUD, " ", null, null),
                        SanctionErrorCode.SANCTION_INVALID_REASON),
                Arguments.of(
                        command(DispositionType.WARNING, null, REPORTS, ReasonCode.FRAUD, "가".repeat(1001), null, null),
                        SanctionErrorCode.SANCTION_INVALID_REASON),
                Arguments.of(
                        command(DispositionType.PERMANENT_BAN, null, REPORTS, ReasonCode.FRAUD, "사유", " ", "token"),
                        SanctionErrorCode.SANCTION_REAUTHENTICATION_REQUIRED),
                Arguments.of(
                        command(DispositionType.PERMANENT_BAN, null, REPORTS, ReasonCode.FRAUD, "사유", "provider", null),
                        SanctionErrorCode.SANCTION_REAUTHENTICATION_REQUIRED));
    }

    @ParameterizedTest
    @MethodSource("invalidDisposals")
    @DisplayName("처분 입력 오류는 저장소나 외부 계약을 호출하기 전에 거절한다")
    void validatesDisposalBeforeAnyDependency(DisposeCommand command, SanctionErrorCode expected) {
        // given
        // when
        var failure = catchThrowableOfType(() -> service.dispose(command), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(expected);
        verifyNoInteractions(reports, decisions, dispositions, lifts, states, reauthentication, identity, time, events);
    }

    static Stream<Arguments> invalidLifts() {
        UUID id = UUID.randomUUID();
        return Stream.of(
                Arguments.of(
                        new LiftCommand(OPERATOR, id, " ", "provider", "token"),
                        SanctionErrorCode.SANCTION_INVALID_REASON),
                Arguments.of(
                        new LiftCommand(OPERATOR, id, "가".repeat(1001), "provider", "token"),
                        SanctionErrorCode.SANCTION_INVALID_REASON),
                Arguments.of(
                        new LiftCommand(OPERATOR, id, "사유", null, "token"),
                        SanctionErrorCode.SANCTION_REAUTHENTICATION_REQUIRED),
                Arguments.of(
                        new LiftCommand(OPERATOR, id, "사유", "provider", " "),
                        SanctionErrorCode.SANCTION_REAUTHENTICATION_REQUIRED));
    }

    @ParameterizedTest
    @MethodSource("invalidLifts")
    @DisplayName("해제 입력 오류는 재인증과 저장소 접근보다 먼저 거절한다")
    void validatesLiftBeforeAnyDependency(LiftCommand command, SanctionErrorCode expected) {
        // given
        // when
        var failure = catchThrowableOfType(() -> service.lift(command), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(expected);
        verifyNoInteractions(reports, decisions, dispositions, lifts, states, reauthentication, identity, time, events);
    }
}
