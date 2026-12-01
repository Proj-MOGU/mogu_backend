package com.mogu.post.domain;

import com.mogu.common.error.BusinessException;
import java.util.Set;
import java.util.regex.Pattern;

public final class PostContentPolicy {
    // 구분자에는 숫자가 없어 반복 구간에서 숫자와 구분자를 나누는 백트래킹이 커지지 않는다.
    private static final Pattern PHONE = Pattern.compile(
            "(?<![0-9])(?:0|\\+[^\\p{L}\\p{N}]*+8[^\\p{L}\\p{N}]*+2)(?:[^\\p{L}\\p{N}]*[0-9])+(?![0-9])");
    private static final Pattern URL = Pattern.compile(
            "https?://|www\\.|[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|kr|co|me|io|ly|gg|to|app|link|shop|store|site|xyz|info|biz|page)(?![a-z0-9])");
    private static final Pattern EMAIL = Pattern.compile("[a-z0-9._%+-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}");
    private static final String MESSENGER_NAME =
            "(?<![a-z0-9가-힣])(?:카카오톡|카톡|카카오|갠톡|오픈톡|오픈채팅|텔레그램|텔레|라인|위챗|인스타그램|인스타|디엠|kakaotalk|kakao|katalk|ktalk|telegram|line|wechat|instagram|insta|dm)";
    // 메신저 이름과 ID 사이에 기호를 몇 개 끼워도 막고, possessive 반복으로 백트래킹이 커지지 않는다.
    private static final Pattern MESSENGER = Pattern.compile(MESSENGER_NAME
            + "[^a-z0-9가-힣]*+(?:(?:아이디|id)[^a-z0-9가-힣]*+)?[a-z][a-z0-9_.-]{3,}"
            + "|(?<![a-z0-9])@[a-z][a-z0-9_.]{2,}");
    private final Set<String> forbidden;
    private final Set<String> forbiddenExceptions;
    private final Set<String> prohibited;
    private final Set<String> prohibitedExceptions;

    public PostContentPolicy(
            Set<String> forbidden,
            Set<String> forbiddenExceptions,
            Set<String> prohibited,
            Set<String> prohibitedExceptions) {
        this.forbidden = Set.copyOf(forbidden);
        this.forbiddenExceptions = Set.copyOf(forbiddenExceptions);
        this.prohibited = Set.copyOf(prohibited);
        this.prohibitedExceptions = Set.copyOf(prohibitedExceptions);
    }

    public void validate(RecruitmentPost post) {
        checkKeywords(post.title(), forbidden, forbiddenExceptions, PostErrorCode.FORBIDDEN_WORD_TITLE);
        checkKeywords(post.body(), forbidden, forbiddenExceptions, PostErrorCode.FORBIDDEN_WORD_BODY);
        checkKeywords(post.productName(), forbidden, forbiddenExceptions, PostErrorCode.FORBIDDEN_WORD_PRODUCT_NAME);
        checkKeywords(post.storeName(), forbidden, forbiddenExceptions, PostErrorCode.FORBIDDEN_WORD_STORE_NAME);
        checkKeywords(
                post.place().placeName(), forbidden, forbiddenExceptions, PostErrorCode.FORBIDDEN_WORD_PLACE_NAME);
        checkContact(post.title(), PostErrorCode.EXTERNAL_CONTACT_TITLE);
        checkContact(post.body(), PostErrorCode.EXTERNAL_CONTACT_BODY);
        checkKeywords(post.productName(), prohibited, prohibitedExceptions, PostErrorCode.PROHIBITED_ITEM_PRODUCT_NAME);
        checkKeywords(post.body(), prohibited, prohibitedExceptions, PostErrorCode.PROHIBITED_ITEM_BODY);
    }

    private static void checkKeywords(String value, Set<String> keywords, Set<String> exceptions, PostErrorCode code) {
        if (value == null) return;
        String normalized = PostTextNormalizer.forPatterns(value);
        StringBuilder filtered = new StringBuilder(normalized.length());
        StringBuilder segment = new StringBuilder();
        normalized.codePoints().forEach(c -> {
            if (Character.isLetterOrDigit(c)) {
                segment.appendCodePoint(c);
            } else {
                appendMaskedSegment(filtered, segment, exceptions);
            }
        });
        appendMaskedSegment(filtered, segment, exceptions);
        for (String keyword : keywords) {
            if (filtered.indexOf(keyword) >= 0) throw new BusinessException(code);
        }
    }

    private static void appendMaskedSegment(StringBuilder filtered, StringBuilder segment, Set<String> exceptions) {
        if (segment.isEmpty()) return;
        String normalized = PostTextNormalizer.forKeywords(segment.toString());
        boolean[] masked = new boolean[normalized.length()];
        for (String exception : exceptions) {
            int start = normalized.indexOf(exception);
            while (start >= 0) {
                java.util.Arrays.fill(masked, start, start + exception.length(), true);
                start = normalized.indexOf(exception, start + 1);
            }
        }
        for (int i = 0; i < normalized.length(); i++) {
            filtered.append(masked[i] ? ' ' : normalized.charAt(i));
        }
        segment.setLength(0);
    }

    private static void checkContact(String value, PostErrorCode code) {
        if (value == null) return;
        // NFKC가 기호를 글자로 바꿔 구분자가 사라지는 우회를 막고, 전각 숫자는 NFKC 결과로 검사한다.
        checkContactPatterns(PostTextNormalizer.forPatterns(value), code);
        checkContactPatterns(PostTextNormalizer.forPatternsWithoutCompatibility(value), code);
    }

    private static void checkContactPatterns(String normalized, PostErrorCode code) {
        if (EMAIL.matcher(normalized).find()
                || URL.matcher(normalized).find()
                || MESSENGER.matcher(normalized).find()) {
            throw new BusinessException(code);
        }
        var matcher = PHONE.matcher(normalized);
        while (matcher.find()) {
            long digits = matcher.group().chars().filter(Character::isDigit).count();
            if (digits >= 9) throw new BusinessException(code);
        }
    }
}
