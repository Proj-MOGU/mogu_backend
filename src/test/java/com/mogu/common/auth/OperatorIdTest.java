package com.mogu.common.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OperatorIdTest {
    @Test
    @DisplayName("운영자 식별자는 UUID 문자열로 왕복 변환된다")
    void uuidRoundTrips() {
        // given
        var value = "00000000-0000-4000-8000-000000000001";
        // when
        var operatorId = OperatorId.from(value);
        // then
        assertThat(operatorId.value()).isEqualTo(UUID.fromString(value));
        assertThat(operatorId.toString()).isEqualTo(value);
        assertThat(OperatorId.from(operatorId.toString())).isEqualTo(operatorId);
    }

    @Test
    @DisplayName("잘못된 문자열과 축약 UUID를 거부한다")
    void invalidUuidIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> OperatorId.from("not-a-uuid")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OperatorId.from("1-1-1-1-1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("문자열과 생성자에서 null을 거부한다")
    void nullIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> new OperatorId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("operatorId is required");
        assertThatThrownBy(() -> OperatorId.from(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
