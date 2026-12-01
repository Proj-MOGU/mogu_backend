package com.mogu.common.groupbuy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GroupIdTest {
    @Test
    @DisplayName("정상 UUID 문자열을 그룹 식별자로 변환한다")
    void validUuidIsParsed() {
        // given
        var value = "00000000-0000-7000-8000-000000000001";
        // when
        var group = GroupId.from(value);
        // then
        assertThat(group.value()).isEqualTo(UUID.fromString(value));
        assertThat(group.toString()).isEqualTo(value);
    }

    @Test
    @DisplayName("잘못된 문자열과 축약 UUID를 거부한다")
    void invalidUuidIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> GroupId.from("1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("groupId must be a UUID");
        assertThatThrownBy(() -> GroupId.from("1-1-1-1-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("groupId must be a UUID");
        assertThatThrownBy(() -> GroupId.from(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("groupId must be a UUID");
    }

    @Test
    @DisplayName("문자열과 생성자에서 null을 거부한다")
    void nullIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> GroupId.from(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("groupId must be a UUID");
        assertThatThrownBy(() -> new GroupId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("groupId is required");
    }

    @Test
    @DisplayName("같은 UUID를 가진 그룹 식별자는 동등하다")
    void equalityDependsOnUuid() {
        // given
        var first = GroupId.from("00000000-0000-7000-8000-000000000001");
        var same = GroupId.from("00000000-0000-7000-8000-000000000001");
        var different = GroupId.from("00000000-0000-7000-8000-000000000002");
        // when / then
        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same);
        assertThat(first).isNotEqualTo(different);
    }
}
