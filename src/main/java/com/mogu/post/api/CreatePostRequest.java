package com.mogu.post.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import com.mogu.post.domain.RecruitmentPostDraft;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import tools.jackson.databind.annotation.JsonDeserialize;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreatePostRequest(
        @Schema(description = "모집 유형", example = "GROUP_BUY")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.PostTypeValue.class)
        PostType type,

        @Schema(description = "제목. 앞뒤 공백 제거 후 줄바꿈·제어 문자 없이 2~40자", example = "감자 함께 구매해요")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.TextValue.class)
        String title,

        @Schema(description = "본문. 앞뒤 공백 제거 후 1~2000자. 줄바꿈 허용", example = "함께 나누실 분을 모집합니다.")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.TextValue.class)
        String body,

        @Schema(description = "공구주 포함 모집 인원. 2~10명", example = "4")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.IntegerValue.class)
        Integer capacity,

        @Schema(description = "1인 분담 금액. 정수 원 단위 1~500000", example = "5000")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.LongValue.class)
        Long sharePrice,

        @Schema(description = "등록 10분 후 이상. 공동구매 14일, 배달 3시간 이내", example = "2026-12-01T10:00:00Z")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.InstantValue.class)
        Instant deadline,

        @Schema(description = "참여 방식. 등록 후 변경 불가", example = "APPROVAL")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.JoinModeValue.class)
        JoinMode joinMode,

        @Schema(description = "공동구매 필수 상품명. 1~40자. 배달에서는 보내지 않는다", example = "감자")
        @JsonDeserialize(using = PostJsonTypes.TextValue.class)
        String productName,

        @Schema(description = "공동구매 필수 상품 분류. 배달에서는 보내지 않는다", example = "FOOD")
        @JsonDeserialize(using = PostJsonTypes.ProductCategoryValue.class)
        ProductCategory productCategory,

        @Schema(description = "배달 필수 가게 이름. 1~30자. 공동구매에서는 보내지 않는다", example = "동네 식당")
        @JsonDeserialize(using = PostJsonTypes.TextValue.class)
        String storeName,

        @Schema(description = "배달 필수 음식 분류. 공동구매에서는 보내지 않는다", example = "KOREAN")
        @JsonDeserialize(using = PostJsonTypes.FoodCategoryValue.class)
        FoodCategory foodCategory,

        @Schema(
                description = "거래 장소",
                example = "{\"placeType\":\"PUBLIC\",\"placeName\":\"동네 공원"
                        + " 입구\",\"latitude\":37.5665,\"longitude\":126.978}")
        @NotNull(message = "필수 항목을 입력해 주세요.")
        @Valid
        PlaceRequest place) {
    @AssertTrue(message = "공동구매는 상품명과 상품 분류, 배달은 가게 이름과 음식 분류가 필수입니다.")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isTypeFieldsPresent() {
        if (type == null) return true;
        return type == PostType.GROUP_BUY
                ? productName != null && productCategory != null
                : storeName != null && foodCategory != null;
    }

    RecruitmentPostDraft toDraft() {
        return new RecruitmentPostDraft(
                type,
                title,
                body,
                capacity,
                sharePrice,
                deadline,
                joinMode,
                productName,
                productCategory,
                storeName,
                foodCategory,
                place.toDomain());
    }
}
