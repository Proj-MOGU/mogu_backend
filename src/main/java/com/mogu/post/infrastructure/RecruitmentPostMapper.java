package com.mogu.post.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.post.PostId;
import com.mogu.post.domain.RecruitmentPlace;
import com.mogu.post.domain.RecruitmentPost;

final class RecruitmentPostMapper {
    private RecruitmentPostMapper() {}

    static RecruitmentPostJpaEntity toJpaEntity(RecruitmentPost post) {
        return new RecruitmentPostJpaEntity(
                post.id().value(),
                post.authorId().value(),
                post.type(),
                post.title(),
                post.body(),
                post.capacity(),
                post.currentCount(),
                post.sharePrice(),
                post.deadline(),
                post.joinMode(),
                post.status(),
                post.closedAt(),
                post.createdAt(),
                post.updatedAt(),
                post.deletedAt(),
                post.productName(),
                post.productCategory(),
                post.storeName(),
                post.foodCategory(),
                post.place().placeType(),
                post.place().placeName(),
                post.place().latitude(),
                post.place().longitude(),
                post.place().blurredLatitude(),
                post.place().blurredLongitude(),
                post.contentFingerprint());
    }

    static RecruitmentPost toDomain(RecruitmentPostJpaEntity entity) {
        return RecruitmentPost.reconstitute(
                new PostId(entity.id()),
                new MemberId(entity.authorId()),
                entity.type(),
                entity.title(),
                entity.body(),
                entity.capacity(),
                entity.currentCount(),
                entity.sharePrice(),
                entity.deadline(),
                entity.joinMode(),
                entity.status(),
                entity.closedAt(),
                entity.createdAt(),
                entity.updatedAt(),
                entity.deletedAt(),
                entity.productName(),
                entity.productCategory(),
                entity.storeName(),
                entity.foodCategory(),
                RecruitmentPlace.reconstitute(
                        entity.placeType(),
                        entity.placeName(),
                        entity.latitude(),
                        entity.longitude(),
                        entity.blurredLatitude(),
                        entity.blurredLongitude()));
    }
}
