package com.mogu.payment.domain;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentDeadlinePolicyTest {
    @Test
    @DisplayName("기본 기간은 배달 30분 공동구매 24시간 구독 3일이다")
    void defaultDurations() {
        // Given
        var policy = PaymentDeadlinePolicy.defaults();
        // When / Then
        assertThat(policy.durationFor(GroupType.DELIVERY)).isEqualTo(Duration.ofMinutes(30));
        assertThat(policy.durationFor(GroupType.GROUP_PURCHASE)).isEqualTo(Duration.ofHours(24));
        assertThat(policy.durationFor(GroupType.SUBSCRIPTION)).isEqualTo(Duration.ofDays(3));
        assertThat(policy.deadlineFor(GroupType.DELIVERY, NOW, null)).isEqualTo(NOW.plusSeconds(1800));
        assertThat(policy.deadlineFor(GroupType.GROUP_PURCHASE, NOW, null)).isEqualTo(NOW.plusSeconds(86400));
    }

    @Test
    @DisplayName("구독 기한은 요청 시각과 관계없이 서울 주기 날짜 자정부터 계산한다")
    void subscriptionUsesSeoulMidnight() {
        // Given
        var date = LocalDate.of(2027, 1, 15);
        // When
        var deadline = POLICY.deadlineFor(GroupType.SUBSCRIPTION, NOW, date);
        // Then
        assertThat(deadline).isEqualTo(Instant.parse("2027-01-17T15:00:00Z"));
    }

    @Test
    @DisplayName("주입한 기간을 모든 유형의 기한과 재개 기간에 사용한다")
    void customDurations() {
        // Given
        var policy = new PaymentDeadlinePolicy(Duration.ofMinutes(1), Duration.ofHours(2), Duration.ofDays(4));
        // When / Then
        assertThat(policy.deadlineFor(GroupType.DELIVERY, NOW, null)).isEqualTo(NOW.plusSeconds(60));
        assertThat(policy.deadlineFor(GroupType.GROUP_PURCHASE, NOW, null)).isEqualTo(NOW.plusSeconds(7200));
        assertThat(policy.deadlineFor(GroupType.SUBSCRIPTION, NOW, LocalDate.of(2027, 1, 15)))
                .isEqualTo(Instant.parse("2027-01-18T15:00:00Z"));
        assertThat(policy.durationFor(GroupType.SUBSCRIPTION)).isEqualTo(Duration.ofDays(4));
    }

    @Test
    @DisplayName("기간은 필수이며 양수여야 한다")
    void rejectsInvalidDurations() {
        // Given
        var day = Duration.ofDays(1);
        // When / Then
        assertThatIllegalArgumentException().isThrownBy(() -> new PaymentDeadlinePolicy(null, day, day));
        assertThatIllegalArgumentException().isThrownBy(() -> new PaymentDeadlinePolicy(day, Duration.ZERO, day));
        assertThatIllegalArgumentException().isThrownBy(() -> new PaymentDeadlinePolicy(day, day, day.negated()));
    }
}
