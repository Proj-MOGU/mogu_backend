package com.mogu.post.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.RecruitmentPlace;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "공개 장소는 이름·정확 좌표를 포함한다. 주거지는 placeType만 포함하며 이름·정확 좌표·흐린 좌표는 없다.")
public record PlaceResponse(
        @Schema(description = "거래 장소 종류", example = "PUBLIC")
        PlaceType placeType,

        @Schema(description = "공개 장소의 이름. 주거지에서는 생략", example = "동네 공원 입구")
        String placeName,

        @Schema(description = "공개 장소의 위도. 주거지에서는 생략", example = "37.5665")
        BigDecimal latitude,

        @Schema(description = "공개 장소의 경도. 주거지에서는 생략", example = "126.9780")
        BigDecimal longitude) {
    static PlaceResponse from(RecruitmentPlace place) {
        return place.placeType() == PlaceType.RESIDENCE
                ? new PlaceResponse(place.placeType(), null, null, null)
                : new PlaceResponse(place.placeType(), place.placeName(), place.latitude(), place.longitude());
    }
}
