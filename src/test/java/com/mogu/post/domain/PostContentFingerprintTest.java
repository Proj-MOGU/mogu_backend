package com.mogu.post.domain;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PostContentFingerprintTest {
    private String fingerprint(String title, String body) {
        var original = RecruitmentPost.create(AUTHOR, draft(), NOW);
        return RecruitmentPost.reconstitute(
                        original.id(),
                        original.authorId(),
                        original.type(),
                        title,
                        body,
                        original.capacity(),
                        original.currentCount(),
                        original.sharePrice(),
                        original.deadline(),
                        original.joinMode(),
                        original.status(),
                        original.closedAt(),
                        original.createdAt(),
                        original.updatedAt(),
                        original.deletedAt(),
                        original.productName(),
                        original.productCategory(),
                        original.storeName(),
                        original.foodCategory(),
                        original.place())
                .contentFingerprint();
    }

    @Test
    @DisplayName("공백과 특수문자만 다른 제목과 본문의 지문은 같다")
    void ignoresWhitespaceAndPunctuation() {
        // given / when
        String actual = fingerprint("공구 해요!!", "같이 사요");
        // then
        assertThat(actual).matches("[0-9a-f]{64}").isEqualTo(fingerprint("공구해요", "같이  사요."));
    }

    @Test
    @DisplayName("제목과 본문 경계가 다른 글의 지문은 다르다")
    void distinguishesTitleBodyBoundary() {
        // given / when / then
        assertThat(fingerprint("ab", "c")).isNotEqualTo(fingerprint("a", "bc"));
    }

    @Test
    @DisplayName("본문의 한글 채움 문자는 지문에 영향을 주지 않는다")
    void ignoresHangulFillerInBody() {
        // given / when / then
        assertThat(fingerprint("공구해요", "같이\u3164사요")).isEqualTo(fingerprint("공구해요", "같이사요"));
    }

    @Test
    @DisplayName("본문의 허용하지 않는 문자 체계의 글자는 지문에 영향을 주지 않는다")
    void ignoresDisallowedScriptInBody() {
        // given / when / then
        assertThat(fingerprint("공구해요", "같이" + Character.toString(0x13441) + "사요"))
                .isEqualTo(fingerprint("공구해요", "같이사요"));
    }

    @Test
    @DisplayName("한글 자모와 그 사이에 보이지 않는 문자가 있는 본문의 지문은 같다")
    void normalizesHangulJamoInBody() {
        // given / when / then
        assertThat(fingerprint("제목", "가"))
                .isEqualTo(fingerprint("제목", "ᄀ\u200dᅡ"))
                .isEqualTo(fingerprint("제목", "가"));
    }
}
