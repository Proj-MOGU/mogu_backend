package com.mogu.post.domain;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.error.BusinessException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class PostTextValidationTest {
    @ParameterizedTest
    @MethodSource("invalidTexts")
    @DisplayName("모든 글자 항목은 제어 문자와 금지된 유니코드 서식 문자를 항목별 오류로 거부한다")
    void rejectsUnsafeCharacters(TextField field, String text) {
        // given / when / then
        assertThatThrownBy(() -> createWithText(field, text))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(field.error));
    }

    static Stream<Arguments> invalidTexts() {
        return Arrays.stream(TextField.values())
                .flatMap(field -> Stream.of("\u202E", "\u200B", "\t", "\r", "\u0000", "\n")
                        .filter(character -> field != TextField.BODY || !character.equals("\n"))
                        .map(character -> Arguments.of(field, character + "모집 글")));
    }

    @ParameterizedTest
    @EnumSource(TextField.class)
    @DisplayName("이모지 결합용 ZWJ 시퀀스는 모든 글자 항목에서 허용한다")
    void acceptsEmojiJoinerSequences(TextField field) {
        // given
        String text = "가족 👨‍👩‍👧 모집";
        // when / then
        assertThatCode(() -> createWithText(field, text)).doesNotThrowAnyException();
    }

    private RecruitmentPost createWithText(TextField field, String text) {
        var d = draft(
                field == TextField.STORE ? PostType.DELIVERY : PostType.GROUP_BUY, "모집 제목", 2, 1, NOW.plusSeconds(600));
        var place = field == TextField.PLACE
                ? RecruitmentPlace.create(PlaceType.PUBLIC, text, new BigDecimal("37"), new BigDecimal("127"))
                : d.place();
        var input = new RecruitmentPostDraft(
                d.type(),
                field == TextField.TITLE ? text : d.title(),
                field == TextField.BODY ? text : d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                field == TextField.PRODUCT ? text : d.productName(),
                d.productCategory(),
                field == TextField.STORE ? text : d.storeName(),
                d.foodCategory(),
                place);
        return RecruitmentPost.create(AUTHOR, input, NOW);
    }

    enum TextField {
        TITLE(PostErrorCode.INVALID_TITLE),
        BODY(PostErrorCode.INVALID_BODY),
        PRODUCT(PostErrorCode.INVALID_PRODUCT_NAME),
        STORE(PostErrorCode.INVALID_STORE_NAME),
        PLACE(PostErrorCode.INVALID_PLACE_NAME);

        private final PostErrorCode error;

        TextField(PostErrorCode error) {
            this.error = error;
        }
    }
}
