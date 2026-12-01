package com.mogu.post.domain;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.mogu.common.error.BusinessException;
import com.mogu.post.infrastructure.PostContentConfig;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostContentPolicyTest {
    private final PostContentPolicy policy = new PostContentConfig().postContentPolicy();

    static Stream<Arguments> contacts() {
        return Stream.of(
                        "010-1234-5678",
                        "01012345678",
                        "010 1234 5678",
                        "010\u20281234\u20285678",
                        "010\u20291234\u20295678",
                        "010\u200d1234\u200d5678",
                        "010" + Character.toString(0x13441) + "1234" + Character.toString(0x13441) + "5678",
                        "010\ufff01234\ufff05678",
                        "010\u31641234\u31645678",
                        "010\uffa01234\uffa05678",
                        "010----1234----5678",
                        "010\n\n\n\n1234\n\n\n\n5678",
                        "010 . - . 1234 . - . 5678",
                        "010\ufe0f1234\ufe0f5678",
                        "010/1234/5678",
                        "010_1234_5678",
                        "010*1234*5678",
                        "010♡1234♡5678",
                        "010™1234™5678",
                        "010℡1234℡5678",
                        "010😀1234😀5678",
                        "010\u00a01234\u00a05678",
                        "010\u30001234\u30005678",
                        "010 1234 5678 99",
                        "+8♡2 2 1234 5678",
                        "+8-2 2 1234 5678",
                        "+ 8 2 10 1234 5678",
                        "+82 010 1234 5678",
                        "0101234567812345",
                        "０１０-１２３４-５６７８",
                        "+82 10 1234 5678",
                        "02-123-4567",
                        "https://a.b",
                        "www.mogu",
                        "open.kakao.com/o/abc",
                        "naver.com",
                        "naver." + Character.toString(0x13441) + "com",
                        "naver.\u2065com",
                        "naver." + new String(Character.toChars(0xE0000)) + "com",
                        "naver.\u3164com",
                        "naver\u200d.com",
                        "naver\ufe0f.com",
                        "t.me/abcd",
                        "abc@naver.com",
                        "카톡 아이디: mogu123",
                        "카톡 mogu123",
                        "카" + Character.toString(0x13441) + "톡 mogu123",
                        "카ᄐ\u200dᅩᆨ mogu123",
                        "문의 카ᄐ\u200dᅩᆨ-------mogu123",
                        "카톡-------mogu123",
                        "카톡♡♡♡♡♡♡♡mogu123",
                        "텔레그램 ~~~ 아이디 ~~~ mogu99",
                        "문의 카톡-------mogu123",
                        "문의 카톡℀mogu123",
                        "문의 카톡♡♡♡♡♡♡♡mogu123",
                        "문의 텔레그램 ~~~ 아이디 ~~~ mogu99",
                        "연락은 카톡 @mogu123",
                        "텔레 @mogu_deal",
                        "인스타 mogu.shop",
                        "@m\u2065o\u2065gu",
                        "@mogu_deal")
                .flatMap(value -> Stream.of(
                        Arguments.of("title", value, PostErrorCode.EXTERNAL_CONTACT_TITLE),
                        Arguments.of("body", value, PostErrorCode.EXTERNAL_CONTACT_BODY)));
    }

    @ParameterizedTest
    @MethodSource("contacts")
    @DisplayName("전화번호와 링크 이메일 및 메신저 아이디는 제목과 본문에서 거절한다")
    void rejectsContacts(String field, String value, PostErrorCode expected) {
        // given
        var post =
                field.equals("title") && (value.contains("\u2028") || value.contains("\u2029") || value.contains("\n"))
                        ? reconstituteWithTitle(value)
                        : RecruitmentPost.create(AUTHOR, withText(field, value), NOW);
        // when / then
        assertThatThrownBy(() -> policy.validate(post))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(expected));
    }

    private static RecruitmentPost reconstituteWithTitle(String title) {
        var post = RecruitmentPost.create(AUTHOR, withText("title", "일반 제목"), NOW);
        return RecruitmentPost.reconstitute(
                post.id(),
                post.authorId(),
                post.type(),
                title,
                post.body(),
                post.capacity(),
                post.currentCount(),
                post.sharePrice(),
                post.deadline(),
                post.joinMode(),
                post.status(),
                post.closedAt(),
                post.createdAt(),
                post.updatedAt(),
                post.deletedAt(),
                post.productName(),
                post.productCategory(),
                post.storeName(),
                post.foodCategory(),
                post.place());
    }

    @ParameterizedTest
    @CsvSource({
        "title,씨 발,FORBIDDEN_WORD_TITLE",
        "title,씨ᄇ\u200dᅡᆯ,FORBIDDEN_WORD_TITLE",
        "title,씨\u3164발,FORBIDDEN_WORD_TITLE",
        "title,시발 점 근처,FORBIDDEN_WORD_TITLE",
        "body,ㅅ ㅂ 진짜,FORBIDDEN_WORD_BODY",
        "title,ＦＵＣＫ,FORBIDDEN_WORD_TITLE",
        "title,ㅅㅂ,FORBIDDEN_WORD_TITLE",
        "productName,씨발,FORBIDDEN_WORD_PRODUCT_NAME",
        "storeName,씨발,FORBIDDEN_WORD_STORE_NAME",
        "placeName,씨발,FORBIDDEN_WORD_PLACE_NAME",
        "productName,참이슬 소주 20병,PROHIBITED_ITEM_PRODUCT_NAME",
        "body,맥주 같이 사요,PROHIBITED_ITEM_BODY",
        "body,맥주 잔뜩 팝니다,PROHIBITED_ITEM_BODY",
        "body,맥주.잔뜩 팝니다,PROHIBITED_ITEM_BODY",
        "productName,마약 김밥,PROHIBITED_ITEM_PRODUCT_NAME",
        "productName,문화 상품권,PROHIBITED_ITEM_PRODUCT_NAME",
        "productName,강아지 분양,PROHIBITED_ITEM_PRODUCT_NAME"
    })
    @DisplayName("정규화된 금칙어와 금지 품목은 해당 항목의 오류 코드로 거절한다")
    void rejectsKeywords(String field, String value, PostErrorCode expected) {
        // given
        var post = RecruitmentPost.create(AUTHOR, withText(field, value), NOW);
        // when / then
        assertThatThrownBy(() -> policy.validate(post))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "body"})
    @DisplayName("금칙어 사이에 허용하지 않는 문자 체계의 글자를 넣어도 거절한다")
    void rejectsForbiddenWordWithDisallowedScript(String field) {
        // given
        String value = "씨" + Character.toString(0x13441) + "발";
        PostErrorCode expected =
                field.equals("title") ? PostErrorCode.FORBIDDEN_WORD_TITLE : PostErrorCode.FORBIDDEN_WORD_BODY;
        var post = RecruitmentPost.create(AUTHOR, withText(field, value), NOW);
        // when / then
        assertThatThrownBy(() -> policy.validate(post))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(expected));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "가격 15,000원",
                "2026.12.01 마감",
                "3명 모집",
                "500ml 2병",
                "10시 30분",
                "0.5kg",
                "0.5kg 3개, 2.5kg 1개",
                "카톡으로 말해요",
                "온라인 주문",
                "가이드라인 지켜요",
                "3.5 kg",
                "1+1 행사",
                "online shop 주문",
                "온라인 mall 최저가",
                "인스타 감성 cup 세트",
                "라인업 좋아요",
                "시발점 근처 공구",
                "동네 친구 구해요"
            })
    @DisplayName("일반 문구와 금칙어 예외어는 제목과 본문에 허용한다")
    void acceptsOrdinaryText(String value) {
        // given / when / then
        for (String field : java.util.List.of("title", "body")) {
            assertThatCode(() -> policy.validate(RecruitmentPost.create(AUTHOR, withText(field, value), NOW)))
                    .doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("긴 구분자와 반복 숫자 입력을 1초 안에 검사한다")
    void checksLongPhoneCandidatesWithinOneSecond() {
        // given
        var separatorPost = RecruitmentPost.create(AUTHOR, withText("body", "0" + "-".repeat(1998) + "x"), NOW);
        var repeatedPost = RecruitmentPost.create(AUTHOR, withText("body", "0-".repeat(1000)), NOW);
        // when / then
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            assertThatCode(() -> policy.validate(separatorPost)).doesNotThrowAnyException();
            assertThatThrownBy(() -> policy.validate(repeatedPost))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.EXTERNAL_CONTACT_BODY));
        });
    }

    @Test
    @DisplayName("긴 메신저 구분자와 반복된 메신저 이름을 1초 안에 검사한다")
    void checksLongMessengerCandidatesWithinOneSecond() {
        // given
        var separatorPost = RecruitmentPost.create(AUTHOR, withText("body", "카톡" + "-".repeat(1998)), NOW);
        var repeatedPost = RecruitmentPost.create(AUTHOR, withText("body", "카톡 ".repeat(660)), NOW);
        // when / then
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            assertThatCode(() -> policy.validate(separatorPost)).doesNotThrowAnyException();
            assertThatCode(() -> policy.validate(repeatedPost)).doesNotThrowAnyException();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"마약김밥 10줄", "맥주잔 6개 세트", "맥주잔(6개)", "와인잔을 팔아요", "반려동물 사료", "비타민워터", "무알콜맥주"})
    @DisplayName("금지 품목 예외어와 일반 상품은 허용한다")
    void acceptsAllowedProducts(String value) {
        // given / when / then
        assertThatCode(() -> policy.validate(RecruitmentPost.create(AUTHOR, withText("productName", value), NOW)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("제목 금칙어가 본문 연락처보다 우선한다")
    void checksForbiddenTitleBeforeBodyContact() {
        // given
        var d = withText("title", "씨 발");
        var input = new RecruitmentPostDraft(
                d.type(),
                d.title(),
                "010-1234-5678",
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                null,
                null,
                d.place());
        // when / then
        assertThatThrownBy(() -> policy.validate(RecruitmentPost.create(AUTHOR, input, NOW)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.FORBIDDEN_WORD_TITLE));
    }

    @Test
    @DisplayName("예외어를 지운 경계에서 새 금칙어를 만들지 않고 다른 금칙어는 거절한다")
    void preservesExceptionBoundariesAndOtherOccurrences() {
        // given / when / then
        assertThatCode(() -> policy.validate(RecruitmentPost.create(AUTHOR, withText("title", "씨시발점발"), NOW)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.validate(RecruitmentPost.create(AUTHOR, withText("title", "시발점 씨발"), NOW)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.FORBIDDEN_WORD_TITLE));
    }

    @Test
    @DisplayName("서로 겹치는 예외어도 원문에서 모든 위치를 가린다")
    void masksOverlappingExceptions() {
        // given
        var custom = new PostContentPolicy(
                java.util.Set.of("de"), java.util.Set.of("abc", "cde"), java.util.Set.of(), java.util.Set.of());
        var post = RecruitmentPost.create(AUTHOR, withText("title", "abcde"), NOW);
        // when / then
        assertThatCode(() -> custom.validate(post)).doesNotThrowAnyException();
    }
}
