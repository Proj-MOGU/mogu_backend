package com.mogu.post.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mogu.post.application.RecruitmentPostResult;
import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

public record PostResponse(
        @Schema(description = "모집 글 식별자", example = "00000000-0000-4000-8000-000000000001")
        UUID postId,

        @Schema(description = "모집 유형", example = "GROUP_BUY")
        PostType type,

        @Schema(description = "제목. 앞뒤 공백 제거 후 줄바꿈·제어 문자 없이 2~40자", example = "감자 함께 구매해요")
        String title,

        @Schema(description = "본문. 앞뒤 공백 제거 후 1~2000자. 줄바꿈 허용", example = "함께 나누실 분을 모집합니다.")
        String body,

        @Schema(description = "로그인한 작성자 식별자", example = "00000000-0000-7000-8000-000000000001")
        UUID authorId,

        @Schema(description = "공구주 포함 모집 인원. 2~10명", example = "4")
        int capacity,

        @Schema(description = "작성자를 포함한 현재 인원. 등록 시 1", example = "1")
        int currentCount,

        @Schema(description = "1인 분담 금액. 정수 원 단위 1~500000", example = "5000")
        long sharePrice,

        @Schema(description = "등록 10분 후 이상. 공동구매 14일, 배달 3시간 이내", example = "2026-12-01T10:00:00Z")
        Instant deadline,

        @Schema(description = "참여 방식. 등록 후 변경 불가", example = "APPROVAL")
        JoinMode joinMode,

        @Schema(description = "조회 시각 기준 모집 상태. 마감 시각부터 CLOSED로 표시", example = "RECRUITING")
        PostStatus status,

        @Schema(description = "작성자가 마감한 시각. 이번 API에서는 null", example = "2026-12-01T10:00:00Z")
        Instant closedAt,

        @Schema(description = "서버 등록 시각", example = "2026-12-01T09:00:00Z")
        Instant createdAt,

        @Schema(description = "서버 수정 시각", example = "2026-12-01T09:00:00Z")
        Instant updatedAt,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "공동구매 필수 상품명. 1~40자. 배달 응답에서는 생략", example = "감자")
        String productName,

        @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(description = "공동구매 필수 상품 분류. 배달 응답에서는 생략", example = "FOOD")
        ProductCategory productCategory,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "배달 필수 가게 이름. 1~30자. 공동구매 응답에서는 생략", example = "동네 식당")
        String storeName,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "배달 필수 음식 분류. 공동구매 응답에서는 생략", example = "KOREAN")
        FoodCategory foodCategory,

        @Schema(description = "거래 장소. 주거지는 placeType만 포함하며 좌표·이름은 없다", example = "{\"placeType\":\"RESIDENCE\"}")
        PlaceResponse place) {
    static PostResponse from(RecruitmentPostResult result) {
        var post = result.post();
        return new PostResponse(
                post.id().value(),
                post.type(),
                post.title(),
                post.body(),
                post.authorId().value(),
                post.capacity(),
                post.currentCount(),
                post.sharePrice(),
                post.deadline(),
                post.joinMode(),
                result.status(),
                post.closedAt(),
                post.createdAt(),
                post.updatedAt(),
                post.productName(),
                post.productCategory(),
                post.storeName(),
                post.foodCategory(),
                PlaceResponse.from(post.place()));
    }
}
