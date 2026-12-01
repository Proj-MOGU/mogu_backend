package com.mogu.post;

import com.mogu.common.auth.MemberId;
import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import com.mogu.post.domain.RecruitmentPlace;
import com.mogu.post.domain.RecruitmentPostDraft;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

public final class PostFixtures {
    public static final Instant NOW = Instant.parse("2026-12-01T00:00:00.123456Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final MemberId AUTHOR = MemberId.from("00000000-0000-7000-8000-000000000001");

    private PostFixtures() {}

    public static RecruitmentPlace place(PlaceType type) {
        return RecruitmentPlace.create(type, " 동네 공원 ", new BigDecimal("37.5665"), new BigDecimal("126.9780"));
    }

    public static RecruitmentPostDraft withText(String field, String value) {
        var d = draft(
                field.equals("storeName") ? PostType.DELIVERY : PostType.GROUP_BUY,
                "감자 공구",
                4,
                5000,
                NOW.plusSeconds(3600));
        return new RecruitmentPostDraft(
                d.type(),
                field.equals("title") ? value : d.title(),
                field.equals("body") ? value : d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                field.equals("productName") ? value : d.productName(),
                d.productCategory(),
                field.equals("storeName") ? value : d.storeName(),
                d.foodCategory(),
                field.equals("placeName")
                        ? RecruitmentPlace.create(
                                PlaceType.PUBLIC, value, new BigDecimal("37.5665"), new BigDecimal("126.978"))
                        : d.place());
    }

    public static RecruitmentPostDraft draft() {
        return draft(PostType.GROUP_BUY, " 감자 공구 ", 4, 5000, NOW.plusSeconds(3600));
    }

    public static RecruitmentPostDraft draft(PostType type, String title, int capacity, long price, Instant deadline) {
        return new RecruitmentPostDraft(
                type,
                title,
                " 함께 나눠요\n모집합니다 ",
                capacity,
                price,
                deadline,
                JoinMode.APPROVAL,
                type == PostType.GROUP_BUY ? " 감자 " : null,
                type == PostType.GROUP_BUY ? ProductCategory.FOOD : null,
                type == PostType.DELIVERY ? " 동네 식당 " : null,
                type == PostType.DELIVERY ? FoodCategory.KOREAN : null,
                place(PlaceType.PUBLIC));
    }
}
