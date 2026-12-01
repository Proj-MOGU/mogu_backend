package com.mogu.post.domain;

import com.mogu.common.error.BusinessException;

final class PostText {
    private PostText() {}

    static String normalize(String value, int min, int max, boolean multiline, PostErrorCode error) {
        if (value == null
                || value.codePoints()
                        .anyMatch(c -> (Character.isISOControl(c) && !(multiline && c == '\n'))
                                || (Character.getType(c) == Character.FORMAT && c != 0x200D)
                                || (!multiline && (c == 0x2028 || c == 0x2029)))) {
            throw new BusinessException(error);
        }
        return normalizeLength(value, min, max, error);
    }

    private static String normalizeLength(String value, int min, int max, PostErrorCode error) {
        if (value == null) throw new BusinessException(error);
        String normalized = value.strip();
        int length = normalized.codePointCount(0, normalized.length());
        if (length < min || length > max) throw new BusinessException(error);
        return normalized;
    }
}
