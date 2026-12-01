package com.mogu.groupbuy.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupStatus;
import com.mogu.groupbuy.domain.GroupType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GroupBuyMapperTest {
    private final GroupBuyMapper mapper = new GroupBuyMapper();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("도메인 변환은 모든 칸과 비어 있는 선택 칸을 보존한다")
    void toDomainMapsEveryField(boolean nullable) {
        // given
        UUID id = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        Instant time = Instant.parse("2026-12-01T12:00:00.123456Z");
        var source = new GroupBuyJpaEntity(
                id,
                nullable ? "SUBSCRIPTION" : "DELIVERY",
                member,
                nullable ? null : post,
                "DISSOLVED",
                time,
                nullable ? null : 7L);

        // when
        var result = mapper.toDomain(source);

        // then
        assertThat(result.id()).isEqualTo(new GroupId(id));
        assertThat(result.type()).isEqualTo(nullable ? GroupType.SUBSCRIPTION : GroupType.DELIVERY);
        assertThat(result.hostId()).isEqualTo(new MemberId(member));
        assertThat(result.postId()).isEqualTo(nullable ? null : new PostId(post));
        assertThat(result.status()).isEqualTo(GroupStatus.DISSOLVED);
        assertThat(result.createdAt()).isEqualTo(time);
        assertThat(result.version()).isEqualTo(nullable ? null : 7L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("영속 엔티티 변환은 모든 칸과 비어 있는 선택 칸을 보존한다")
    void toJpaEntityMapsEveryField(boolean nullable) {
        // given
        UUID id = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        Instant time = Instant.parse("2026-12-01T12:00:00.123456Z");
        var source = GroupBuy.reconstitute(
                new GroupId(id),
                nullable ? GroupType.SUBSCRIPTION : GroupType.DELIVERY,
                new MemberId(member),
                nullable ? null : new PostId(post),
                GroupStatus.DISSOLVED,
                time,
                nullable ? null : 7L);

        // when
        var result = mapper.toJpaEntity(source);

        // then
        assertThat(result.id()).isEqualTo(id);
        assertThat(result.type()).isEqualTo(nullable ? "SUBSCRIPTION" : "DELIVERY");
        assertThat(result.hostMemberId()).isEqualTo(member);
        assertThat(result.postId()).isEqualTo(nullable ? null : post);
        assertThat(result.status()).isEqualTo("DISSOLVED");
        assertThat(result.createdAt()).isEqualTo(time);
        assertThat(result.version()).isEqualTo(nullable ? null : 7L);
    }

    @Test
    @DisplayName("알 수 없는 저장 상태는 숨기거나 보정하지 않는다")
    void rejectsUnknownStoredEnum() {
        // given
        var source = new GroupBuyJpaEntity(
                UUID.randomUUID(), "UNKNOWN", UUID.randomUUID(), UUID.randomUUID(), "ACTIVE", Instant.now(), 0L);

        // when / then
        assertThatIllegalArgumentException().isThrownBy(() -> mapper.toDomain(source));
    }
}
