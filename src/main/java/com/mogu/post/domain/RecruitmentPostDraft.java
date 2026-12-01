package com.mogu.post.domain;

import java.time.Instant;

public record RecruitmentPostDraft(
        PostType type,
        String title,
        String body,
        int capacity,
        long sharePrice,
        Instant deadline,
        JoinMode joinMode,
        String productName,
        ProductCategory productCategory,
        String storeName,
        FoodCategory foodCategory,
        RecruitmentPlace place) {}
