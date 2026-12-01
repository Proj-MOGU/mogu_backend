package com.mogu.sanction.domain;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.*;
import com.mogu.report.domain.ReasonCode;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class LoginBlockCalculatorTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");
    private static final MemberId MEMBER = new MemberId(UUID.randomUUID());

    private static Disposition disposition(DispositionType type, Integer days, Instant start) {
        return Disposition.create(
                MEMBER,
                type,
                days,
                ReasonCode.FRAUD,
                "사유",
                new OperatorId(UUID.randomUUID()),
                start,
                List.of(UUID.randomUUID()));
    }

    static Stream<Arguments> transitions() {
        var none = LoginBlock.none();
        var permanent = LoginBlock.permanent();
        var timed = new LoginBlock(false, NOW.plusSeconds(600));
        var other = new LoginBlock(false, NOW.plusSeconds(1200));
        return Stream.of(
                Arguments.of(permanent, permanent, false),
                Arguments.of(none, permanent, true),
                Arguments.of(timed, permanent, true),
                Arguments.of(timed, timed, false),
                Arguments.of(none, timed, true),
                Arguments.of(permanent, timed, true),
                Arguments.of(other, timed, true),
                Arguments.of(none, none, false),
                Arguments.of(timed, none, true),
                Arguments.of(permanent, none, true));
    }

    @ParameterizedTest
    @MethodSource("transitions")
    @DisplayName("최종 값 비교표의 같은 값과 다른 값을 모두 구분한다")
    void comparesEveryTransition(LoginBlock old, LoginBlock next, boolean changed) {
        // given
        var state = MemberSanctionState.reconstitute(MEMBER, old.until(), old.permanentlyBanned(), NOW);
        // when
        boolean actual = LoginBlockCalculator.changed(state, next, NOW);
        // then
        assertThat(actual).isEqualTo(changed);
    }

    @Test
    @DisplayName("짧은 정지는 긴 정지를 줄이지 않고 기간을 이어 붙이지 않는다")
    void keepsLongestSuspension() {
        // given
        var longOne = disposition(DispositionType.SUSPENSION, 30, NOW.minusSeconds(100));
        var shortOne = disposition(DispositionType.SUSPENSION, 1, NOW);
        // when
        var actual = LoginBlockCalculator.calculate(List.of(shortOne, longOne), NOW);
        // then
        assertThat(actual).isEqualTo(new LoginBlock(false, longOne.endsAt()));
    }

    @Test
    @DisplayName("기간 정지와 영구 정지가 함께 있으면 무기한이다")
    void permanentBanDominates() {
        // given
        var temporary = disposition(DispositionType.SUSPENSION, 30, NOW);
        var permanent = disposition(DispositionType.PERMANENT_BAN, null, NOW);
        // when
        var actual = LoginBlockCalculator.calculate(List.of(temporary, permanent), NOW);
        // then
        assertThat(actual).isEqualTo(LoginBlock.permanent());
    }

    @Test
    @DisplayName("만료 경계와 과거 처분 및 경고는 차단하지 않는다")
    void ignoresExpiredAndWarning() {
        // given
        var boundary = disposition(DispositionType.SUSPENSION, 1, NOW.minus(Duration.ofDays(1)));
        var expired = disposition(DispositionType.SUSPENSION, 1, NOW.minus(Duration.ofDays(2)));
        var warning = disposition(DispositionType.WARNING, null, NOW);
        // when
        var actual = LoginBlockCalculator.calculate(List.of(boundary, expired, warning), NOW);
        // then
        assertThat(actual).isEqualTo(LoginBlock.none());
        assertThat(LoginBlockCalculator.calculate(List.of(), NOW)).isEqualTo(LoginBlock.none());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    @DisplayName("이전 차단 값이 만료되었으면 이미 차단 없음으로 비교한다")
    void treatsExpiredPreviousAsNone(long seconds) {
        // given
        var old = MemberSanctionState.reconstitute(MEMBER, NOW.plusSeconds(seconds), false, NOW.minusSeconds(10));
        // when
        boolean removed = LoginBlockCalculator.changed(old, LoginBlock.none(), NOW);
        boolean added = LoginBlockCalculator.changed(old, new LoginBlock(false, NOW.plusSeconds(10)), NOW);
        // then
        assertThat(removed).isFalse();
        assertThat(added).isTrue();
    }
}
