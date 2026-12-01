package com.mogu.report.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.report.domain.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.context.ApplicationEventPublisher;

class ReportDismissalServiceValidationTest {
    private static final OperatorId OPERATOR = new OperatorId(UUID.randomUUID());
    private final ReportRepository reports = mock(ReportRepository.class);
    private final ReportDecisionRepository decisions = mock(ReportDecisionRepository.class);
    private final OperatorIdentity identity = mock(OperatorIdentity.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReportDismissalService service = new ReportDismissalService(reports, decisions, identity, events);

    static Stream<Arguments> invalidIds() {
        var id = UUID.randomUUID();
        return Stream.of(
                Arguments.of((Object) null),
                Arguments.of(List.of()),
                Arguments.of(List.of(id, id)),
                Arguments.of(Arrays.asList(id, null)),
                Arguments.of(Stream.generate(UUID::randomUUID).limit(101).toList()));
    }

    @ParameterizedTest
    @MethodSource("invalidIds")
    @DisplayName("비어 있거나 중복되거나 백 개를 초과하거나 null을 포함한 신고 목록을 거절한다")
    void rejectsInvalidReportIds(List<UUID> ids) {
        // given
        var command = new DismissReportsCommand(OPERATOR, ids, "기각 사유");
        // when
        var failure = catchThrowableOfType(() -> service.dismiss(command), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_REPORT_IDS);
        verifyNoInteractions(reports, decisions, identity, events);
    }

    static Stream<Arguments> invalidReasons() {
        return Stream.of(
                Arguments.of((Object) null), Arguments.of(""), Arguments.of(" \t\n"), Arguments.of("a".repeat(1001)));
    }

    @ParameterizedTest
    @MethodSource("invalidReasons")
    @DisplayName("기각 사유가 없거나 공백이거나 천 자를 초과하면 거절한다")
    void rejectsInvalidReasons(String reason) {
        // given
        var command = new DismissReportsCommand(OPERATOR, List.of(UUID.randomUUID()), reason);
        // when
        var failure = catchThrowableOfType(() -> service.dismiss(command), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_REASON);
        verifyNoInteractions(reports, decisions, identity, events);
    }

    @Test
    @DisplayName("명령 또는 운영자가 없으면 저장소를 호출하지 않고 거절한다")
    void rejectsMissingCommandOrOperator() {
        // given
        var command = new DismissReportsCommand(null, List.of(UUID.randomUUID()), "사유");
        // when
        var nullCommand = catchThrowableOfType(() -> service.dismiss(null), BusinessException.class);
        var nullOperator = catchThrowableOfType(() -> service.dismiss(command), BusinessException.class);
        // then
        assertThat(nullCommand.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_INPUT);
        assertThat(nullOperator.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_INPUT);
        verifyNoInteractions(reports, decisions, identity, events);
    }

    @Test
    @DisplayName("신고 백 개와 천 자 사유는 허용하고 명령 목록은 외부 변경에서 보호한다")
    void acceptsBoundaryValuesAndCopiesCommandIds() {
        // given
        var source = new ArrayList<UUID>();
        var evidence = new ArrayList<Report>();
        for (int i = 0; i < 100; i++) {
            var report = Report.create(
                    new MemberId(UUID.randomUUID()),
                    ReportTargetType.MEMBER,
                    UUID.randomUUID(),
                    new MemberId(UUID.randomUUID()),
                    ReasonCode.FRAUD,
                    null,
                    "{}",
                    Instant.now());
            source.add(report.id());
            evidence.add(report);
        }
        var command = new DismissReportsCommand(OPERATOR, source, "a".repeat(1000));
        when(reports.findAllByIds(command.reportIds())).thenReturn(evidence);
        source.clear();
        // when
        var result = service.dismiss(command);
        // then
        assertThat(result).hasSize(100).containsExactlyElementsOf(command.reportIds());
        verify(decisions, times(100)).save(any(ReportDecision.class));
        verifyNoInteractions(events);
        assertThatThrownBy(() -> command.reportIds().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("기각 판단 생성은 처분 없이 운영자 사유와 마이크로초 시각을 보존한다")
    void createsDismissedDecision() {
        // given
        UUID reportId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-01T12:00:00.123456789Z");
        // when
        var decision = ReportDecision.dismiss(reportId, OPERATOR, "기각 사유", now);
        // then
        assertThat(decision.id()).isNotNull();
        assertThat(decision.reportId()).isEqualTo(reportId);
        assertThat(decision.result()).isEqualTo(ReportDecisionResult.DISMISSED);
        assertThat(decision.dispositionId()).isNull();
        assertThat(decision.operatorId()).isEqualTo(OPERATOR);
        assertThat(decision.reason()).isEqualTo("기각 사유");
        assertThat(decision.decidedAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00.123456Z"));
    }
}
