package com.mogu.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberPostingRestrictionLiftedTest {
    @Test
    @DisplayName("정상 값으로 생성하면 각 필드 값을 반환한다")
    void returnsProvidedValues() {
        // given
        var memberId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        // when
        var event = new MemberPostingRestrictionLifted(memberId);
        // then
        assertThat(event.memberId()).isEqualTo(memberId);
    }

    @Test
    @DisplayName("각 필드의 null을 거부한다")
    void rejectsNullFields() {
        // given
        var memberId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        // when
        // then
        assertThatThrownBy(() -> new MemberPostingRestrictionLifted(null)).isInstanceOf(NullPointerException.class);
    }
}
