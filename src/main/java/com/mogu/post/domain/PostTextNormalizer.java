package com.mogu.post.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

public final class PostTextNormalizer {
    // HANGUL CHOSEONG FILLER, HANGUL JUNGSEONG FILLER, HANGUL FILLER,
    // HALFWIDTH HANGUL FILLER, BRAILLE PATTERN BLANK
    private static final Set<Integer> INVISIBLE_FILLERS = Set.of(0x115F, 0x1160, 0x3164, 0xFFA0, 0x2800);
    private static final Set<Character.UnicodeScript> ALLOWED_SCRIPTS = Set.of(
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.LATIN,
            Character.UnicodeScript.COMMON,
            Character.UnicodeScript.INHERITED,
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA);

    private PostTextNormalizer() {}

    public static String forPatterns(String value) {
        // 자모 사이의 문자를 먼저 제거해야 정규화할 때 한글 음절로 조합된다.
        return removeInvisibleCharacters(Normalizer.normalize(removeInvisibleCharacters(value), Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT));
    }

    public static String forPatternsWithoutCompatibility(String value) {
        return removeInvisibleCharacters(Normalizer.normalize(removeInvisibleCharacters(value), Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT));
    }

    // 검사와 지문 생성에만 사용하며 저장하는 제목과 본문은 변경하지 않는다.
    // 서비스가 쓰는 문자 체계 밖의 문자를 지워 빈칸처럼 보이는 다른 문자 체계의 글자로 검사를 피하지 못하게 한다.
    private static String removeInvisibleCharacters(String value) {
        StringBuilder result = new StringBuilder();
        value.codePoints()
                .filter(c -> {
                    int type = Character.getType(c);
                    // Unicode Default_Ignorable_Code_Point 중 Java가 미할당으로 보는 문자와 사용자 정의 영역 문자를 제거한다.
                    return !INVISIBLE_FILLERS.contains(c)
                            && ALLOWED_SCRIPTS.contains(Character.UnicodeScript.of(c))
                            && type != Character.FORMAT
                            && type != Character.UNASSIGNED
                            && type != Character.PRIVATE_USE
                            && type != Character.NON_SPACING_MARK
                            && type != Character.ENCLOSING_MARK
                            && type != Character.COMBINING_SPACING_MARK;
                })
                .forEach(result::appendCodePoint);
        return result.toString();
    }

    public static String forKeywords(String value) {
        StringBuilder result = new StringBuilder();
        forPatterns(value).codePoints().filter(Character::isLetterOrDigit).forEach(result::appendCodePoint);
        return result.toString();
    }
}
