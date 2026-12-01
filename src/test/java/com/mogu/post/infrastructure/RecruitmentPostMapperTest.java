package com.mogu.post.infrastructure;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.post.PostId;
import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import com.mogu.post.domain.RecruitmentPlace;
import com.mogu.post.domain.RecruitmentPost;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RecruitmentPostMapperTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000037");

    @ParameterizedTest
    @EnumSource(PostType.class)
    @DisplayName("도메인에서 영속성으로 모든 필드와 nullable 필드를 명시적으로 매핑한다")
    void mapsToJpaEntity(PostType type) {
        // given
        var post = RecruitmentPost.reconstitute(
                new PostId(ID),
                AUTHOR,
                type,
                "제목",
                "본문\n다음 줄",
                10,
                3,
                500000L,
                NOW.plusSeconds(600),
                JoinMode.INSTANT,
                PostStatus.CLOSED,
                NOW.plusSeconds(300),
                NOW,
                NOW.plusSeconds(300),
                NOW.plusSeconds(400),
                type == PostType.GROUP_BUY ? "감자" : null,
                type == PostType.GROUP_BUY ? ProductCategory.FOOD : null,
                type == PostType.DELIVERY ? "식당" : null,
                type == PostType.DELIVERY ? FoodCategory.KOREAN : null,
                RecruitmentPlace.reconstitute(
                        PlaceType.RESIDENCE,
                        "주거지",
                        new BigDecimal("37.5665"),
                        new BigDecimal("126.978"),
                        new BigDecimal("37.5675"),
                        new BigDecimal("126.981")));
        // when
        var actual = RecruitmentPostMapper.toJpaEntity(post);
        // then
        assertThat(actual.contentFingerprint()).hasSize(64).isEqualTo(post.contentFingerprint());
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.authorId()).isEqualTo(AUTHOR.value());
        assertThat(actual.type()).isEqualTo(type);
        assertThat(actual.title()).isEqualTo("제목");
        assertThat(actual.body()).isEqualTo("본문\n다음 줄");
        assertThat(actual.capacity()).isEqualTo(10);
        assertThat(actual.currentCount()).isEqualTo(3);
        assertThat(actual.sharePrice()).isEqualTo(500000L);
        assertThat(actual.deadline()).isEqualTo(NOW.plusSeconds(600));
        assertThat(actual.joinMode()).isEqualTo(JoinMode.INSTANT);
        assertThat(actual.status()).isEqualTo(PostStatus.CLOSED);
        assertThat(actual.closedAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(actual.createdAt()).isEqualTo(NOW);
        assertThat(actual.updatedAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(actual.deletedAt()).isEqualTo(NOW.plusSeconds(400));
        assertThat(actual.productName()).isEqualTo(type == PostType.GROUP_BUY ? "감자" : null);
        assertThat(actual.productCategory()).isEqualTo(type == PostType.GROUP_BUY ? ProductCategory.FOOD : null);
        assertThat(actual.storeName()).isEqualTo(type == PostType.DELIVERY ? "식당" : null);
        assertThat(actual.foodCategory()).isEqualTo(type == PostType.DELIVERY ? FoodCategory.KOREAN : null);
        assertThat(actual.placeType()).isEqualTo(PlaceType.RESIDENCE);
        assertThat(actual.placeName()).isEqualTo("주거지");
        assertThat(actual.latitude()).isEqualByComparingTo(new BigDecimal("37.5665"));
        assertThat(actual.longitude()).isEqualByComparingTo(new BigDecimal("126.978"));
        assertThat(actual.blurredLatitude()).isEqualByComparingTo(new BigDecimal("37.5675"));
        assertThat(actual.blurredLongitude()).isEqualByComparingTo(new BigDecimal("126.981"));
    }

    @ParameterizedTest
    @EnumSource(PostType.class)
    @DisplayName("영속성에서 도메인으로 모든 필드와 nullable 필드를 명시적으로 복원한다")
    void mapsToDomain(PostType type) {
        // given
        var entity = new RecruitmentPostJpaEntity(
                ID,
                AUTHOR.value(),
                type,
                "제목",
                "본문\n다음 줄",
                10,
                3,
                500000L,
                NOW.plusSeconds(600),
                JoinMode.INSTANT,
                PostStatus.CLOSED,
                NOW.plusSeconds(300),
                NOW,
                NOW.plusSeconds(300),
                NOW.plusSeconds(400),
                type == PostType.GROUP_BUY ? "감자" : null,
                type == PostType.GROUP_BUY ? ProductCategory.FOOD : null,
                type == PostType.DELIVERY ? "식당" : null,
                type == PostType.DELIVERY ? FoodCategory.KOREAN : null,
                PlaceType.RESIDENCE,
                "주거지",
                new BigDecimal("37.5665"),
                new BigDecimal("126.978"),
                new BigDecimal("37.5675"),
                new BigDecimal("126.981"),
                null);
        // when
        var actual = RecruitmentPostMapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(new PostId(ID));
        assertThat(actual.authorId().value()).isEqualTo(AUTHOR.value());
        assertThat(actual.type()).isEqualTo(type);
        assertThat(actual.title()).isEqualTo("제목");
        assertThat(actual.body()).isEqualTo("본문\n다음 줄");
        assertThat(actual.capacity()).isEqualTo(10);
        assertThat(actual.currentCount()).isEqualTo(3);
        assertThat(actual.sharePrice()).isEqualTo(500000L);
        assertThat(actual.deadline()).isEqualTo(NOW.plusSeconds(600));
        assertThat(actual.joinMode()).isEqualTo(JoinMode.INSTANT);
        assertThat(actual.status()).isEqualTo(PostStatus.CLOSED);
        assertThat(actual.closedAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(actual.createdAt()).isEqualTo(NOW);
        assertThat(actual.updatedAt()).isEqualTo(NOW.plusSeconds(300));
        assertThat(actual.deletedAt()).isEqualTo(NOW.plusSeconds(400));
        assertThat(actual.productName()).isEqualTo(type == PostType.GROUP_BUY ? "감자" : null);
        assertThat(actual.productCategory()).isEqualTo(type == PostType.GROUP_BUY ? ProductCategory.FOOD : null);
        assertThat(actual.storeName()).isEqualTo(type == PostType.DELIVERY ? "식당" : null);
        assertThat(actual.foodCategory()).isEqualTo(type == PostType.DELIVERY ? FoodCategory.KOREAN : null);
        assertThat(actual.place().placeType()).isEqualTo(PlaceType.RESIDENCE);
        assertThat(actual.place().placeName()).isEqualTo("주거지");
        assertThat(actual.place().latitude()).isEqualByComparingTo(new BigDecimal("37.5665"));
        assertThat(actual.place().longitude()).isEqualByComparingTo(new BigDecimal("126.978"));
        assertThat(actual.place().blurredLatitude()).isEqualByComparingTo(new BigDecimal("37.5675"));
        assertThat(actual.place().blurredLongitude()).isEqualByComparingTo(new BigDecimal("126.981"));
    }
}
