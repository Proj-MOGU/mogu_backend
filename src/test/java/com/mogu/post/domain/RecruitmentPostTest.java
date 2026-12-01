package com.mogu.post.domain;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RecruitmentPostTest {
    @ParameterizedTest
    @CsvSource({"1,false", "2,true", "10,true", "11,false"})
    @DisplayName("모집 인원은 작성자를 포함해 2명부터 10명까지 허용한다")
    void validatesCapacity(int capacity, boolean valid) {
        // given
        var input = draft(PostType.GROUP_BUY, "제목", capacity, 1, NOW.plusSeconds(600));
        // when / then
        check(input, valid, PostErrorCode.INVALID_CAPACITY);
    }

    @ParameterizedTest
    @CsvSource({"-1,false", "0,false", "1,true", "500000,true", "500001,false"})
    @DisplayName("분담 금액은 1원부터 50만원까지 허용한다")
    void validatesPrice(long price, boolean valid) {
        // given
        var input = draft(PostType.GROUP_BUY, "제목", 2, price, NOW.plusSeconds(600));
        // when / then
        check(input, valid, PostErrorCode.INVALID_SHARE_PRICE);
    }

    @ParameterizedTest
    @CsvSource({
        "GROUP_BUY,599,false",
        "GROUP_BUY,600,true",
        "GROUP_BUY,1209600,true",
        "GROUP_BUY,1209601,false",
        "DELIVERY,599,false",
        "DELIVERY,600,true",
        "DELIVERY,10800,true",
        "DELIVERY,10801,false"
    })
    @DisplayName("유형별 마감 시각의 하한과 상한을 검사한다")
    void validatesDeadline(PostType type, long seconds, boolean valid) {
        // given
        var input = draft(type, "제목", 2, 1, NOW.plusSeconds(seconds));
        // when / then
        check(input, valid, PostErrorCode.INVALID_DEADLINE);
    }

    @ParameterizedTest
    @CsvSource({"1,false", "2,true", "40,true", "41,false"})
    @DisplayName("공백을 제거한 제목 길이는 2자부터 40자까지 허용한다")
    void validatesTitleLength(int length, boolean valid) {
        // given
        var input = draft(PostType.GROUP_BUY, "  " + "가".repeat(length) + "  ", 2, 1, NOW.plusSeconds(600));
        // when / then
        check(input, valid, PostErrorCode.INVALID_TITLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"제\n목", "제\r목", "제\t목", "제\u0000목", "\n제목", "제\u2028목", "제\u2029목"})
    @DisplayName("제목의 줄바꿈과 제어 문자는 공백 제거 전에도 거부한다")
    void rejectsTitleControls(String title) {
        // given
        var input = draft(PostType.GROUP_BUY, title, 2, 1, NOW.plusSeconds(600));
        // when / then
        check(input, false, PostErrorCode.INVALID_TITLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "본문\t", "본문\r", "본문\u0000"})
    @DisplayName("빈 본문과 줄바꿈 이외의 제어 문자를 거부한다")
    void rejectsInvalidBody(String body) {
        // given
        var d = draft();
        var input = new RecruitmentPostDraft(
                d.type(),
                d.title(),
                body,
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                d.storeName(),
                d.foodCategory(),
                d.place());
        // when / then
        check(input, false, PostErrorCode.INVALID_BODY);
    }

    @ParameterizedTest
    @CsvSource({"1,true", "2000,true", "2001,false"})
    @DisplayName("본문 길이 경계를 검사한다")
    void validatesBodyLength(int length, boolean valid) {
        // given
        var d = draft();
        var input = new RecruitmentPostDraft(
                d.type(),
                d.title(),
                "나".repeat(length),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                d.storeName(),
                d.foodCategory(),
                d.place());
        // when / then
        check(input, valid, PostErrorCode.INVALID_BODY);
    }

    @ParameterizedTest
    @CsvSource({
        "GROUP_BUY,storeName",
        "GROUP_BUY,foodCategory",
        "DELIVERY,productName",
        "DELIVERY,productCategory",
        "GROUP_BUY,missingName",
        "GROUP_BUY,missingCategory",
        "DELIVERY,missingName",
        "DELIVERY,missingCategory"
    })
    @DisplayName("유형에 맞지 않는 항목과 유형별 필수 항목 누락을 거부한다")
    void rejectsMismatchedFields(PostType type, String field) {
        // given
        var d = draft(type, "제목", 2, 1, NOW.plusSeconds(600));
        var input = new RecruitmentPostDraft(
                type,
                d.title(),
                d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                field.equals("productName")
                        ? "상품"
                        : type == PostType.GROUP_BUY && field.equals("missingName") ? null : d.productName(),
                field.equals("productCategory")
                        ? ProductCategory.FOOD
                        : type == PostType.GROUP_BUY && field.equals("missingCategory") ? null : d.productCategory(),
                field.equals("storeName")
                        ? "가게"
                        : type == PostType.DELIVERY && field.equals("missingName") ? null : d.storeName(),
                field.equals("foodCategory")
                        ? FoodCategory.KOREAN
                        : type == PostType.DELIVERY && field.equals("missingCategory") ? null : d.foodCategory(),
                d.place());
        // when / then
        check(input, false, PostErrorCode.TYPE_MISMATCH);
    }

    @Test
    @DisplayName("등록 시 기본값과 공백 제거 및 마이크로초 정밀도를 적용한다")
    void initializesServerValuesAndTruncatesTime() {
        // given
        Instant nanoNow = NOW.plusNanos(789);
        var d = draft(PostType.GROUP_BUY, " 제목 ", 2, 1, NOW.plusSeconds(601).plusNanos(789));
        // when
        var post = RecruitmentPost.create(AUTHOR, d, nanoNow);
        // then
        assertThat(post.id()).isNotNull();
        assertThat(post.authorId()).isEqualTo(AUTHOR);
        assertThat(post.title()).isEqualTo("제목");
        assertThat(post.body()).isEqualTo("함께 나눠요\n모집합니다");
        assertThat(post.productName()).isEqualTo("감자");
        assertThat(post.currentCount()).isEqualTo(1);
        assertThat(post.status()).isEqualTo(PostStatus.RECRUITING);
        assertThat(post.createdAt()).isEqualTo(NOW);
        assertThat(post.updatedAt()).isEqualTo(NOW);
        assertThat(post.deadline()).isEqualTo(d.deadline().truncatedTo(ChronoUnit.MICROS));
        assertThat(post.closedAt()).isNull();
        assertThat(post.deletedAt()).isNull();
    }

    @Test
    @DisplayName("마감 시각 직전은 모집 중이고 마감 시각부터 마감으로 보이며 저장 상태는 유지한다")
    void computesStatusAtDeadlineWithoutMutation() {
        // given
        var post = RecruitmentPost.create(AUTHOR, draft(), NOW);
        // when / then
        assertThat(post.statusAt(post.deadline().minusNanos(1))).isEqualTo(PostStatus.RECRUITING);
        assertThat(post.statusAt(post.deadline())).isEqualTo(PostStatus.CLOSED);
        assertThat(post.statusAt(post.deadline().plusSeconds(1))).isEqualTo(PostStatus.CLOSED);
        assertThat(post.status()).isEqualTo(PostStatus.RECRUITING);
    }

    @ParameterizedTest
    @CsvSource({
        "GROUP_BUY,0,false",
        "GROUP_BUY,1,true",
        "GROUP_BUY,40,true",
        "GROUP_BUY,41,false",
        "DELIVERY,0,false",
        "DELIVERY,1,true",
        "DELIVERY,30,true",
        "DELIVERY,31,false"
    })
    @DisplayName("공백을 제거한 상품명과 가게 이름의 길이 경계를 검사한다")
    void validatesTypeSpecificNameLengths(PostType type, int length, boolean valid) {
        // given
        var d = draft(type, "제목", 2, 1, NOW.plusSeconds(600));
        String name = " " + "가".repeat(length) + " ";
        var input = new RecruitmentPostDraft(
                type,
                d.title(),
                d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                type == PostType.GROUP_BUY ? name : null,
                d.productCategory(),
                type == PostType.DELIVERY ? name : null,
                d.foodCategory(),
                d.place());
        // when / then
        check(
                input,
                valid,
                type == PostType.GROUP_BUY ? PostErrorCode.INVALID_PRODUCT_NAME : PostErrorCode.INVALID_STORE_NAME);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(PostStatus.class)
    @DisplayName("모집 중인 글만 시각으로 마감 판단하고 나머지 상태는 유지한다")
    void preservesNonRecruitingStatuses(PostStatus status) {
        // given
        var p = RecruitmentPost.create(AUTHOR, draft(), NOW);
        var post = RecruitmentPost.reconstitute(
                p.id(),
                p.authorId(),
                p.type(),
                p.title(),
                p.body(),
                p.capacity(),
                p.currentCount(),
                p.sharePrice(),
                p.deadline(),
                p.joinMode(),
                status,
                null,
                p.createdAt(),
                p.updatedAt(),
                null,
                p.productName(),
                p.productCategory(),
                null,
                null,
                p.place());
        // when / then
        assertThat(post.statusAt(p.deadline())).isEqualTo(status == PostStatus.RECRUITING ? PostStatus.CLOSED : status);
    }

    @ParameterizedTest
    @CsvSource({"40,true", "41,false"})
    @DisplayName("제목의 이모지는 UTF-16 길이 대신 글자 수로 40개까지 허용한다")
    void validatesEmojiTitleLength(int count, boolean valid) {
        // given
        var input = draft(PostType.GROUP_BUY, "😀".repeat(count), 2, 1, NOW.plusSeconds(600));
        // when / then
        check(input, valid, PostErrorCode.INVALID_TITLE);
    }

    private void check(RecruitmentPostDraft input, boolean valid, PostErrorCode code) {
        if (valid)
            assertThatCode(() -> RecruitmentPost.create(AUTHOR, input, NOW)).doesNotThrowAnyException();
        else
            assertThatThrownBy(() -> RecruitmentPost.create(AUTHOR, input, NOW))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            ex -> assertThat(ex.errorCode()).isEqualTo(code));
    }
}
