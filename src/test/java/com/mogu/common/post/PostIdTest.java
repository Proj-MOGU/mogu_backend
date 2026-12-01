package com.mogu.common.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PostIdTest {
    @Test
    @DisplayName("새 모집 글 식별자는 무작위 UUID로 생성한다")
    void createsRandomUuid() {
        // when
        var id = PostId.newId();
        // then
        assertThat(id.value()).isNotNull();
        assertThat(id.value().version()).isEqualTo(4);
        assertThat(PostId.from(id.toString())).isEqualTo(id);
    }

    @Test
    @DisplayName("정상 UUID 문자열을 모집 글 식별자로 변환한다")
    void validUuidIsParsed() {
        // given
        var value = "00000000-0000-7000-8000-000000000001";
        // when
        var post = PostId.from(value);
        // then
        assertThat(post.value()).isEqualTo(UUID.fromString(value));
        assertThat(post.toString()).isEqualTo(value);
    }

    @Test
    @DisplayName("잘못된 문자열과 축약 UUID를 거부한다")
    void invalidUuidIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> PostId.from("1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("postId must be a UUID");
        assertThatThrownBy(() -> PostId.from("1-1-1-1-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("postId must be a UUID");
        assertThatThrownBy(() -> PostId.from(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("postId must be a UUID");
    }

    @Test
    @DisplayName("문자열과 생성자에서 null을 거부한다")
    void nullIsRejected() {
        // given / when / then
        assertThatThrownBy(() -> PostId.from(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("postId must be a UUID");
        assertThatThrownBy(() -> new PostId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("postId is required");
    }

    @Test
    @DisplayName("같은 UUID를 가진 모집 글 식별자는 동등하다")
    void equalityDependsOnUuid() {
        // given
        var first = PostId.from("00000000-0000-7000-8000-000000000001");
        var same = PostId.from("00000000-0000-7000-8000-000000000001");
        var different = PostId.from("00000000-0000-7000-8000-000000000002");
        // when / then
        assertThat(first).isEqualTo(same).hasSameHashCodeAs(same);
        assertThat(first).isNotEqualTo(different);
    }
}
