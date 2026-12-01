package com.mogu.post.domain;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

class PostErrorCodeTest {
    @ParameterizedTest
    @EnumSource(PostErrorCode.class)
    @DisplayName("모든 오류 코드의 상태와 식별 문자열은 명세와 같다")
    void mapsErrorStatuses(PostErrorCode code) {
        // given
        HttpStatus expected = switch (code) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CREATE_TOO_FREQUENT, DAILY_LIMIT_EXCEEDED -> HttpStatus.TOO_MANY_REQUESTS;
            case ACTIVE_LIMIT_EXCEEDED, DUPLICATED -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        // when / then
        assertThat(code.status()).isEqualTo(expected);
        assertThat(code.code()).isEqualTo("POST_" + code.name());
    }
}
