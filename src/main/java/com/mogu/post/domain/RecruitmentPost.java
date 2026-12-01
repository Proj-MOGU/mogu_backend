package com.mogu.post.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.post.PostId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;

public final class RecruitmentPost {
    private final PostId id;
    private final MemberId authorId;
    private final PostType type;
    private final String title;
    private final String body;
    private final int capacity;
    private final int currentCount;
    private final long sharePrice;
    private final Instant deadline;
    private final JoinMode joinMode;
    private final PostStatus status;
    private final Instant closedAt;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final Instant deletedAt;
    private final String productName;
    private final ProductCategory productCategory;
    private final String storeName;
    private final FoodCategory foodCategory;
    private final RecruitmentPlace place;

    private RecruitmentPost(
            PostId id,
            MemberId authorId,
            PostType type,
            String title,
            String body,
            int capacity,
            int currentCount,
            long sharePrice,
            Instant deadline,
            JoinMode joinMode,
            PostStatus status,
            Instant closedAt,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt,
            String productName,
            ProductCategory productCategory,
            String storeName,
            FoodCategory foodCategory,
            RecruitmentPlace place) {
        this.id = id;
        this.authorId = authorId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.capacity = capacity;
        this.currentCount = currentCount;
        this.sharePrice = sharePrice;
        this.deadline = deadline;
        this.joinMode = joinMode;
        this.status = status;
        this.closedAt = closedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deletedAt = deletedAt;
        this.productName = productName;
        this.productCategory = productCategory;
        this.storeName = storeName;
        this.foodCategory = foodCategory;
        this.place = place;
    }

    public static RecruitmentPost create(MemberId authorId, RecruitmentPostDraft draft, Instant now) {
        Objects.requireNonNull(authorId);
        Objects.requireNonNull(draft.type());
        Objects.requireNonNull(draft.joinMode());
        Objects.requireNonNull(draft.place());
        Instant createdAt = now.truncatedTo(ChronoUnit.MICROS);
        String title = PostText.normalize(draft.title(), 2, 40, false, PostErrorCode.INVALID_TITLE);
        String body = PostText.normalize(draft.body(), 1, 2000, true, PostErrorCode.INVALID_BODY);
        if (draft.capacity() < 2 || draft.capacity() > 10) throw new BusinessException(PostErrorCode.INVALID_CAPACITY);
        if (draft.sharePrice() < 1 || draft.sharePrice() > 500000)
            throw new BusinessException(PostErrorCode.INVALID_SHARE_PRICE);
        Duration maximum = draft.type() == PostType.GROUP_BUY ? Duration.ofDays(14) : Duration.ofHours(3);
        if (draft.deadline() == null
                || draft.deadline().isBefore(createdAt.plus(Duration.ofMinutes(10)))
                || draft.deadline().isAfter(createdAt.plus(maximum)))
            throw new BusinessException(PostErrorCode.INVALID_DEADLINE);
        String productName = null;
        String storeName = null;
        if (draft.type() == PostType.GROUP_BUY) {
            if (draft.productName() == null
                    || draft.productCategory() == null
                    || draft.storeName() != null
                    || draft.foodCategory() != null) throw new BusinessException(PostErrorCode.TYPE_MISMATCH);
            productName = PostText.normalize(draft.productName(), 1, 40, false, PostErrorCode.INVALID_PRODUCT_NAME);
        } else {
            if (draft.storeName() == null
                    || draft.foodCategory() == null
                    || draft.productName() != null
                    || draft.productCategory() != null) throw new BusinessException(PostErrorCode.TYPE_MISMATCH);
            storeName = PostText.normalize(draft.storeName(), 1, 30, false, PostErrorCode.INVALID_STORE_NAME);
        }
        return new RecruitmentPost(
                PostId.newId(),
                authorId,
                draft.type(),
                title,
                body,
                draft.capacity(),
                1,
                draft.sharePrice(),
                draft.deadline().truncatedTo(ChronoUnit.MICROS),
                draft.joinMode(),
                PostStatus.RECRUITING,
                null,
                createdAt,
                createdAt,
                null,
                productName,
                draft.productCategory(),
                storeName,
                draft.foodCategory(),
                draft.place());
    }

    public static RecruitmentPost reconstitute(
            PostId id,
            MemberId authorId,
            PostType type,
            String title,
            String body,
            int capacity,
            int currentCount,
            long sharePrice,
            Instant deadline,
            JoinMode joinMode,
            PostStatus status,
            Instant closedAt,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt,
            String productName,
            ProductCategory productCategory,
            String storeName,
            FoodCategory foodCategory,
            RecruitmentPlace place) {
        return new RecruitmentPost(
                id,
                authorId,
                type,
                title,
                body,
                capacity,
                currentCount,
                sharePrice,
                deadline,
                joinMode,
                status,
                closedAt,
                createdAt,
                updatedAt,
                deletedAt,
                productName,
                productCategory,
                storeName,
                foodCategory,
                place);
    }

    public String contentFingerprint() {
        String content = PostTextNormalizer.forKeywords(title) + "\u0000" + PostTextNormalizer.forKeywords(body);
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256", exception);
        }
    }

    public PostStatus statusAt(Instant now) {
        return status == PostStatus.RECRUITING && !now.isBefore(deadline) ? PostStatus.CLOSED : status;
    }

    public PostId id() {
        return id;
    }

    public MemberId authorId() {
        return authorId;
    }

    public PostType type() {
        return type;
    }

    public String title() {
        return title;
    }

    public String body() {
        return body;
    }

    public int capacity() {
        return capacity;
    }

    public int currentCount() {
        return currentCount;
    }

    public long sharePrice() {
        return sharePrice;
    }

    public Instant deadline() {
        return deadline;
    }

    public JoinMode joinMode() {
        return joinMode;
    }

    public PostStatus status() {
        return status;
    }

    public Instant closedAt() {
        return closedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant deletedAt() {
        return deletedAt;
    }

    public String productName() {
        return productName;
    }

    public ProductCategory productCategory() {
        return productCategory;
    }

    public String storeName() {
        return storeName;
    }

    public FoodCategory foodCategory() {
        return foodCategory;
    }

    public RecruitmentPlace place() {
        return place;
    }
}
