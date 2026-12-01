package com.mogu.member.domain;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

public enum ProfileImageType {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");
    private final String contentType;
    private final String extension;

    ProfileImageType(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    public static Optional<ProfileImageType> fromContentType(String value) {
        return Arrays.stream(values())
                .filter(type -> type.contentType.equalsIgnoreCase(value))
                .findFirst();
    }

    public boolean matchesSignature(byte[] head) {
        if (head == null) return false;
        return switch (this) {
            case JPEG -> startsWith(head, new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff}, 0);
            case PNG -> startsWith(head, new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}, 0);
            case WEBP ->
                startsWith(head, "RIFF".getBytes(StandardCharsets.US_ASCII), 0)
                        && startsWith(head, "WEBP".getBytes(StandardCharsets.US_ASCII), 8);
        };
    }

    private static boolean startsWith(byte[] head, byte[] signature, int offset) {
        if (head.length < offset + signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (head[offset + i] != signature[i]) return false;
        return true;
    }
}
