package com.mogu.post.api;

import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.RecruitmentPlace;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import tools.jackson.databind.annotation.JsonDeserialize;

public record PlaceRequest(
        @Schema(description = "거래 장소 종류", example = "PUBLIC")
        @NotNull(message = "장소 종류를 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.PlaceTypeValue.class)
        PlaceType placeType,

        @Schema(description = "장소 이름. 앞뒤 공백 제거 후 1~40자", example = "동네 공원 입구")
        @NotNull(message = "장소 이름을 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.TextValue.class)
        String placeName,

        @Schema(description = "위도. 33~39도", example = "37.5665")
        @NotNull(message = "위도를 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.DecimalValue.class)
        BigDecimal latitude,

        @Schema(description = "경도. 124~132도", example = "126.9780")
        @NotNull(message = "경도를 입력해 주세요.")
        @JsonDeserialize(using = PostJsonTypes.DecimalValue.class)
        BigDecimal longitude) {
    RecruitmentPlace toDomain() {
        return RecruitmentPlace.create(placeType, placeName, latitude, longitude);
    }
}
