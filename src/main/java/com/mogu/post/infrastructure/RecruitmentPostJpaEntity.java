package com.mogu.post.infrastructure;

import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "post_recruitment")
public class RecruitmentPostJpaEntity {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32)
    private PostType type;

    @Column(name = "title", nullable = false, length = 40)
    private String title;

    @Column(name = "body", nullable = false, length = 2000)
    private String body;

    @Column(name = "capacity", nullable = false)
    private int capacity;

    @Column(name = "current_count", nullable = false)
    private int currentCount;

    @Column(name = "share_price", nullable = false)
    private long sharePrice;

    @Column(name = "deadline", nullable = false)
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @Column(name = "join_mode", nullable = false, length = 32)
    private JoinMode joinMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PostStatus status;

    @Column(name = "closed_at", nullable = true)
    private Instant closedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at", nullable = true)
    private Instant deletedAt;

    @Column(name = "product_name", nullable = true, length = 40)
    private String productName;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_category", nullable = true, length = 32)
    private ProductCategory productCategory;

    @Column(name = "store_name", nullable = true, length = 30)
    private String storeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "food_category", nullable = true, length = 32)
    private FoodCategory foodCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "place_type", nullable = false, length = 32)
    private PlaceType placeType;

    @Column(name = "place_name", nullable = false, length = 40)
    private String placeName;

    @Column(name = "latitude", nullable = false, precision = 18, scale = 15)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 18, scale = 15)
    private BigDecimal longitude;

    @Column(name = "blurred_latitude", nullable = false, precision = 18, scale = 15)
    private BigDecimal blurredLatitude;

    @Column(name = "blurred_longitude", nullable = false, precision = 18, scale = 15)
    private BigDecimal blurredLongitude;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "content_fingerprint", length = 64, columnDefinition = "char(64)")
    private String contentFingerprint;

    String contentFingerprint() {
        return contentFingerprint;
    }

    protected RecruitmentPostJpaEntity() {}

    RecruitmentPostJpaEntity(
            UUID id,
            UUID authorId,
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
            PlaceType placeType,
            String placeName,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal blurredLatitude,
            BigDecimal blurredLongitude,
            String contentFingerprint) {
        this.contentFingerprint = contentFingerprint;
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
        this.placeType = placeType;
        this.placeName = placeName;
        this.latitude = latitude;
        this.longitude = longitude;
        this.blurredLatitude = blurredLatitude;
        this.blurredLongitude = blurredLongitude;
    }

    UUID id() {
        return id;
    }

    UUID authorId() {
        return authorId;
    }

    PostType type() {
        return type;
    }

    String title() {
        return title;
    }

    String body() {
        return body;
    }

    int capacity() {
        return capacity;
    }

    int currentCount() {
        return currentCount;
    }

    long sharePrice() {
        return sharePrice;
    }

    Instant deadline() {
        return deadline;
    }

    JoinMode joinMode() {
        return joinMode;
    }

    PostStatus status() {
        return status;
    }

    Instant closedAt() {
        return closedAt;
    }

    Instant createdAt() {
        return createdAt;
    }

    Instant updatedAt() {
        return updatedAt;
    }

    Instant deletedAt() {
        return deletedAt;
    }

    String productName() {
        return productName;
    }

    ProductCategory productCategory() {
        return productCategory;
    }

    String storeName() {
        return storeName;
    }

    FoodCategory foodCategory() {
        return foodCategory;
    }

    PlaceType placeType() {
        return placeType;
    }

    String placeName() {
        return placeName;
    }

    BigDecimal latitude() {
        return latitude;
    }

    BigDecimal longitude() {
        return longitude;
    }

    BigDecimal blurredLatitude() {
        return blurredLatitude;
    }

    BigDecimal blurredLongitude() {
        return blurredLongitude;
    }
}
