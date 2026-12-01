package com.mogu.report.domain;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;

class ReportTest {
    private final MemberId reporter = new MemberId(UUID.randomUUID());
    private final MemberId target = new MemberId(UUID.randomUUID());

    @Test
    @DisplayName("자기 자신 신고를 거절한다")
    void rejectsSelfReport() {
        // given
        // when
        var failure = catchThrowableOfType(
                () -> Report.create(
                        reporter,
                        ReportTargetType.MEMBER,
                        reporter.value(),
                        reporter,
                        ReasonCode.FRAUD,
                        null,
                        "{}",
                        Instant.now()),
                BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_SELF_REPORT);
    }

    @Test
    @DisplayName("기타 사유는 상세 내용이 필수이고 천 자를 넘길 수 없다")
    void validatesDetail() {
        // given
        // when
        var missing = catchThrowableOfType(() -> report(ReasonCode.OTHER, null), BusinessException.class);
        var blank = catchThrowableOfType(() -> report(ReasonCode.OTHER, " "), BusinessException.class);
        var longDetail =
                catchThrowableOfType(() -> report(ReasonCode.FRAUD, "가".repeat(1001)), BusinessException.class);
        // then
        assertThat(missing.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_DETAIL);
        assertThat(blank.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_DETAIL);
        assertThat(longDetail.errorCode()).isEqualTo(ReportErrorCode.REPORT_INVALID_DETAIL);
        assertThat(report(ReasonCode.OTHER, "가".repeat(1000)).detail()).hasSize(1000);
        assertThat(report(ReasonCode.FRAUD, null).detail()).isNull();
    }

    @Test
    @DisplayName("신고 시각은 마이크로초로 절삭한다")
    void truncatesReportTime() {
        // given
        Instant now = Instant.parse("2026-12-01T12:00:00.123456789Z");
        // when
        var actual = Report.create(
                reporter, ReportTargetType.MEMBER, target.value(), target, ReasonCode.FRAUD, null, "{}", now);
        // then
        assertThat(actual.reportedAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00.123456Z"));
    }

    private Report report(ReasonCode reason, String detail) {
        return Report.create(
                reporter, ReportTargetType.MEMBER, target.value(), target, reason, detail, "{}", Instant.now());
    }
}
