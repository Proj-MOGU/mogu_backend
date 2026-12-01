package com.mogu.post.domain;

import com.mogu.common.error.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public final class RecruitmentPlace {
    private final PlaceType placeType;
    private final String placeName;
    private final BigDecimal latitude;
    private final BigDecimal longitude;
    private final BigDecimal blurredLatitude;
    private final BigDecimal blurredLongitude;

    private RecruitmentPlace(
            PlaceType placeType,
            String placeName,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal blurredLatitude,
            BigDecimal blurredLongitude) {
        this.placeType = placeType;
        this.placeName = placeName;
        this.latitude = latitude;
        this.longitude = longitude;
        this.blurredLatitude = blurredLatitude;
        this.blurredLongitude = blurredLongitude;
    }

    public static RecruitmentPlace reconstitute(
            PlaceType placeType,
            String placeName,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal blurredLatitude,
            BigDecimal blurredLongitude) {
        return new RecruitmentPlace(placeType, placeName, latitude, longitude, blurredLatitude, blurredLongitude);
    }

    public PlaceType placeType() {
        return placeType;
    }

    public String placeName() {
        return placeName;
    }

    public BigDecimal latitude() {
        return latitude;
    }

    public BigDecimal longitude() {
        return longitude;
    }

    public BigDecimal blurredLatitude() {
        return blurredLatitude;
    }

    public BigDecimal blurredLongitude() {
        return blurredLongitude;
    }

    public static RecruitmentPlace create(PlaceType type, String name, BigDecimal latitude, BigDecimal longitude) {
        Objects.requireNonNull(type);
        String normalized = PostText.normalize(name, 1, 40, false, PostErrorCode.INVALID_PLACE_NAME);
        if (latitude == null
                || longitude == null
                || latitude.compareTo(new BigDecimal("33")) < 0
                || latitude.compareTo(new BigDecimal("39")) > 0
                || longitude.compareTo(new BigDecimal("124")) < 0
                || longitude.compareTo(new BigDecimal("132")) > 0) {
            throw new BusinessException(PostErrorCode.INVALID_COORDINATES);
        }
        // Match numeric(18,15) before computing the stored grid; never let the DB round across a cell boundary.
        BigDecimal lat = latitude.setScale(15, RoundingMode.DOWN);
        BigDecimal lon = longitude.setScale(15, RoundingMode.DOWN);
        return new RecruitmentPlace(
                type,
                normalized,
                lat,
                lon,
                type == PlaceType.PUBLIC ? lat : center(lat, "0.005"),
                type == PlaceType.PUBLIC ? lon : center(lon, "0.006"));
    }

    private static BigDecimal center(BigDecimal coordinate, String step) {
        BigDecimal grid = new BigDecimal(step);
        return coordinate.divide(grid, 0, RoundingMode.FLOOR).multiply(grid).add(grid.divide(BigDecimal.valueOf(2)));
    }
}
