package com.mogu.post.domain;

import static org.assertj.core.api.Assertions.*;

import java.text.Normalizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostTextNormalizerTest {
    @ParameterizedTest
    @CsvSource({"ＦＵＣＫ,fuck", "AbC123,abc123", "공 구!! １２,공구12", "ㅅ ㅂ,ㅅㅂ"})
    @DisplayName("키워드는 전각과 대소문자 및 구분자와 호환 자모를 정규화한다")
    void normalizesKeywords(String input, String expected) {
        // given
        String normalizedExpected = Normalizer.normalize(expected, Normalizer.Form.NFKC);
        // when
        String actual = PostTextNormalizer.forKeywords(input);
        // then
        assertThat(actual).isEqualTo(normalizedExpected);
    }

    @ParameterizedTest
    @CsvSource({"ＨＴＴＰＳ://A.B,https://a.b", "０１０-１２３４-５６７８,010-1234-5678", "A B!,a b!"})
    @DisplayName("패턴 정규화는 전각과 대소문자만 바꾸고 구분자는 보존한다")
    void preservesPatternSeparators(String input, String expected) {
        // given / when
        String actual = PostTextNormalizer.forPatterns(input);
        // then
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    @DisplayName("패턴 정규화는 포맷 문자를 제거한다")
    void removesFormatCharactersFromPatterns() {
        // given / when / then
        assertThat(PostTextNormalizer.forPatterns("a\u200db")).isEqualTo("ab");
    }

    @Test
    @DisplayName("자모 사이의 보이지 않는 문자를 제거한 뒤 한글 음절로 조합한다")
    void composesHangulAfterRemovingInvisibleCharacters() {
        // given
        String input = "ᄀ\u200dᅡ";
        // when / then
        assertThat(PostTextNormalizer.forPatterns(input)).isEqualTo("가");
        assertThat(PostTextNormalizer.forKeywords(input)).isEqualTo("가");
        assertThat(PostTextNormalizer.forPatternsWithoutCompatibility(input)).isEqualTo("가");
    }

    @Test
    @DisplayName("호환 정규화 없는 패턴 검사는 기호를 보존하고 보이지 않는 문자를 제거한다")
    void preservesCompatibilitySymbolsInPatterns() {
        // given / when / then
        assertThat(PostTextNormalizer.forPatternsWithoutCompatibility("A™\u200db"))
                .isEqualTo("a™b");
    }

    @ParameterizedTest
    @ValueSource(ints = {0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800})
    @DisplayName("패턴 정규화는 보이지 않는 채움 문자를 제거한다")
    void removesInvisibleFillersFromPatterns(int filler) {
        // given
        String input = "a" + Character.toString(filler) + "b";
        // when / then
        assertThat(PostTextNormalizer.forPatterns(input)).isEqualTo("ab");
    }

    @ParameterizedTest
    @ValueSource(ints = {0x2065, 0xFFF0, 0xE0000, 0xE0080, 0xE000})
    @DisplayName("패턴 정규화는 미할당 문자와 사용자 정의 영역 문자를 제거한다")
    void removesUnassignedAndPrivateUseCharactersFromPatterns(int codePoint) {
        // given
        String input = "a" + new String(Character.toChars(codePoint)) + "b";
        // when / then
        assertThat(PostTextNormalizer.forPatterns(input)).isEqualTo("ab");
    }

    @ParameterizedTest
    @ValueSource(ints = {0x13441, 0x13442, 0x0436})
    @DisplayName("허용하지 않는 문자 체계의 글자를 제거한다")
    void removesCharactersOutsideAllowedScripts(int codePoint) {
        // given
        String input = "a" + Character.toString(codePoint) + "b";
        // when / then
        assertThat(PostTextNormalizer.forPatterns(input)).isEqualTo("ab");
    }

    @Test
    @DisplayName("허용된 문자 체계와 기호를 정규화 목적에 맞게 보존한다")
    void preservesAllowedScriptsAndSymbols() {
        // given
        String input = "한글 abc 123 漢字 かな カナ 😀 ①";
        // when / then
        assertThat(PostTextNormalizer.forPatterns(input)).isEqualTo("한글 abc 123 漢字 かな カナ 😀 1");
        assertThat(PostTextNormalizer.forKeywords(input)).isEqualTo("한글abc123漢字かなカナ1");
    }

    @Test
    @DisplayName("패턴 정규화는 한글 영문 숫자를 보존한다")
    void preservesLettersAndDigitsInPatterns() {
        // given / when / then
        assertThat(PostTextNormalizer.forPatterns("한글 abc 123")).isEqualTo("한글 abc 123");
    }

    @ParameterizedTest
    @CsvSource({"a\ufe0fb,ab", "a\u20ddb,ab", "a\u0903b,ab", "한글,한글"})
    @DisplayName("패턴 정규화는 결합 표시를 제거하고 한글 음절을 보존한다")
    void removesCombiningMarksAndPreservesHangul(String input, String expected) {
        // given / when
        String actual = PostTextNormalizer.forPatterns(input);
        // then
        assertThat(actual).isEqualTo(expected);
    }
}
