package com.mogu.sanction.domain;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.report.domain.ReasonCode;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class SanctionDomainTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456789Z");
    private static final MemberId MEMBER = new MemberId(UUID.randomUUID());
    private static final OperatorId OPERATOR = new OperatorId(UUID.randomUUID());

    private Disposition disposition(DispositionType type, Integer days) {
        return Disposition.create(
                MEMBER, type, days, ReasonCode.FRAUD, "사유", OPERATOR, NOW, List.of(UUID.randomUUID()));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 7, 30})
    @DisplayName("기간 정지는 결정 시각에 기간을 더하고 마이크로초로 저장한다")
    void computesEndFromDecisionTime(int days) {
        // given
        Instant expected = NOW.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        // when
        var actual = disposition(DispositionType.SUSPENSION, days);
        // then
        assertThat(actual.startsAt()).isEqualTo(expected);
        assertThat(actual.decidedAt()).isEqualTo(expected);
        assertThat(actual.endsAt()).isEqualTo(expected.plus(Duration.ofDays(days)));
    }

    @ParameterizedTest
    @CsvSource({"WARNING,1", "PERMANENT_BAN,7", "SUSPENSION,0", "SUSPENSION,2", "SUSPENSION,", "SUSPENSION,-1"})
    @DisplayName("처분 종류에 맞지 않는 기간은 거절한다")
    void rejectsInvalidDurations(DispositionType type, Integer days) {
        // given
        // when
        var failure = catchThrowableOfType(() -> disposition(type, days), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_INVALID_DURATION);
    }

    @ParameterizedTest
    @EnumSource(
            value = DispositionType.class,
            names = {"WARNING", "PERMANENT_BAN"})
    @DisplayName("경고와 영구 정지에는 끝 시각과 기간이 없다")
    void hasNoEndForNonTemporaryDispositions(DispositionType type) {
        // given
        // when
        var actual = disposition(type, null);
        // then
        assertThat(actual.durationDays()).isNull();
        assertThat(actual.endsAt()).isNull();
    }

    @Test
    @DisplayName("경고와 만료 경계의 정지는 해제할 수 없다")
    void rejectsNonLiftableDispositions() {
        // given
        var warning = disposition(DispositionType.WARNING, null);
        var suspension = disposition(DispositionType.SUSPENSION, 1);
        // when
        var warningFailure = catchThrowableOfType(() -> warning.requireLiftable(NOW), BusinessException.class);
        var expiredFailure =
                catchThrowableOfType(() -> suspension.requireLiftable(suspension.endsAt()), BusinessException.class);
        // then
        assertThat(warningFailure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_NOT_LIFTABLE);
        assertThat(expiredFailure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_NOT_LIFTABLE);
        assertThatCode(() -> suspension.requireLiftable(NOW)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @DisplayName("빈 해제 사유는 거절한다")
    void rejectsBlankLiftReason(String reason) {
        // given
        // when
        var failure = catchThrowableOfType(
                () -> Lift.create(UUID.randomUUID(), OPERATOR, reason, NOW), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_INVALID_REASON);
    }

    @Test
    @DisplayName("과도한 사유와 중복 근거 및 없는 사유 코드는 거절한다")
    void rejectsInvalidReasonsAndReports() {
        // given
        UUID reportId = UUID.randomUUID();
        // when
        var reasonFailure = catchThrowableOfType(
                () -> Lift.create(reportId, OPERATOR, "가".repeat(1001), NOW), BusinessException.class);
        var reportsFailure = catchThrowableOfType(
                () -> Disposition.create(
                        MEMBER,
                        DispositionType.WARNING,
                        null,
                        ReasonCode.FRAUD,
                        "사유",
                        OPERATOR,
                        NOW,
                        List.of(reportId, reportId)),
                BusinessException.class);
        var codeFailure = catchThrowableOfType(
                () -> Disposition.create(
                        MEMBER, DispositionType.WARNING, null, null, "사유", OPERATOR, NOW, List.of(reportId)),
                BusinessException.class);
        // then
        assertThat(reasonFailure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_INVALID_REASON);
        assertThat(reportsFailure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_INVALID_REPORT_IDS);
        assertThat(codeFailure.errorCode()).isEqualTo(SanctionErrorCode.SANCTION_INVALID_REASON);
    }
}
