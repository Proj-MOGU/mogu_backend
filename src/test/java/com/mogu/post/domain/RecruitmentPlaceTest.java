package com.mogu.post.domain;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.error.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecruitmentPlaceTest {
    @ParameterizedTest
    @CsvSource({
        "33,124,true",
        "39,132,true",
        "32.999999,127,false",
        "39.000001,127,false",
        "37,123.999999,false",
        "37,132.000001,false"
    })
    @DisplayName("한국 좌표 범위의 양 끝은 허용하고 범위 밖은 거부한다")
    void validatesCoordinateBoundaries(String lat, String lon, boolean valid) {
        // given / when / then
        if (valid) assertThatCode(() -> place(PlaceType.PUBLIC, lat, lon)).doesNotThrowAnyException();
        else
            assertThatThrownBy(() -> place(PlaceType.PUBLIC, lat, lon))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.INVALID_COORDINATES));
    }

    @Test
    @DisplayName("같은 주거지 격자의 좌표는 같은 중심을 가지며 원래 좌표와 다르다")
    void blursSameCellToSameCenter() {
        // given
        var first = place(PlaceType.RESIDENCE, "37.5661", "126.9781");
        var second = place(PlaceType.RESIDENCE, "37.5699", "126.9839");
        // when / then
        assertThat(first.blurredLatitude())
                .isEqualByComparingTo("37.5675")
                .isEqualByComparingTo(second.blurredLatitude());
        assertThat(first.blurredLongitude())
                .isEqualByComparingTo("126.981")
                .isEqualByComparingTo(second.blurredLongitude());
        assertThat(first.blurredLatitude()).isNotEqualByComparingTo(first.latitude());
        assertThat(first.blurredLongitude()).isNotEqualByComparingTo(first.longitude());
    }

    @Test
    @DisplayName("위도와 경도 격자 경계 양쪽은 서로 다른 중심을 가진다")
    void separatesBothGridBoundaries() {
        // given
        var before = place(PlaceType.RESIDENCE, "37.5699999999999999", "126.9839999999999999");
        var after = place(PlaceType.RESIDENCE, "37.570", "126.984");
        // when / then
        assertThat(before.blurredLatitude()).isEqualByComparingTo("37.5675");
        assertThat(after.blurredLatitude()).isEqualByComparingTo("37.5725");
        assertThat(before.blurredLongitude()).isEqualByComparingTo("126.981");
        assertThat(after.blurredLongitude()).isEqualByComparingTo("126.987");
    }

    @Test
    @DisplayName("공개 장소의 흐린 좌표는 정확한 좌표와 같다")
    void preservesPublicCoordinates() {
        // given / when
        var place = place(PlaceType.PUBLIC, "37.5665", "126.978");
        // then
        assertThat(place.blurredLatitude()).isEqualByComparingTo(place.latitude());
        assertThat(place.blurredLongitude()).isEqualByComparingTo(place.longitude());
        assertThat(place.placeName()).isEqualTo("공원");
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "40,true", "41,false"})
    @DisplayName("공백을 제거한 장소 이름의 길이를 검사한다")
    void validatesPlaceName(int length, boolean valid) {
        // given
        String name = " " + "가".repeat(length) + " ";
        // when / then
        if (valid)
            assertThat(RecruitmentPlace.create(PlaceType.PUBLIC, name, new BigDecimal("37"), new BigDecimal("127"))
                            .placeName())
                    .isEqualTo("가".repeat(length));
        else
            assertThatThrownBy(() -> RecruitmentPlace.create(
                            PlaceType.PUBLIC, name, new BigDecimal("37"), new BigDecimal("127")))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.INVALID_PLACE_NAME));
    }

    private RecruitmentPlace place(PlaceType type, String lat, String lon) {
        return RecruitmentPlace.create(type, " 공원 ", new BigDecimal(lat), new BigDecimal(lon));
    }
}
