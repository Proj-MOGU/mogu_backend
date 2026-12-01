package com.mogu.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberPostingRestrictedTest {
    @Test
    @DisplayName("정상 값으로 생성하면 각 필드 값을 반환한다")
    void returnsProvidedValues() {
        // given
        var memberId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        var until = Instant.parse("2026-12-01T00:00:00Z");
        // when
        var event = new MemberPostingRestricted(memberId, until);
        // then
        assertThat(event.memberId()).isEqualTo(memberId);
        assertThat(event.until()).isEqualTo(until);
    }

    @Test
    @DisplayName("각 필드의 null을 거부한다")
    void rejectsNullFields() {
        // given
        var memberId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        var until = Instant.parse("2026-12-01T00:00:00Z");
        // when
        // then
        assertThatThrownBy(() -> new MemberPostingRestricted(null, until)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MemberPostingRestricted(memberId, null)).isInstanceOf(NullPointerException.class);
    }
}
