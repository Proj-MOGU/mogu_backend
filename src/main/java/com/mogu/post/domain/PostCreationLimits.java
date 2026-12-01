package com.mogu.post.domain;

import java.time.Duration;

public final class PostCreationLimits {
    public static final Duration INTERVAL = Duration.ofMinutes(1);
    public static final Duration WINDOW = Duration.ofHours(24);
    public static final int DAILY = 10;
    public static final int RECRUITING = 5;

    private PostCreationLimits() {}
}
