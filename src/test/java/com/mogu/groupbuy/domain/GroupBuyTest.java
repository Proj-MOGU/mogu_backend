package com.mogu.groupbuy.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GroupBuyTest {
    @ParameterizedTest
    @EnumSource(
            value = GroupType.class,
            names = {"GROUP_BUY", "DELIVERY"})
    @DisplayName("공동구매와 배달 그룹은 글과 방장을 가진 활성 상태로 생성된다")
    void createsActivePostGroup(GroupType type) {
        // given
        GroupId id = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();
        Instant now = Instant.parse("2026-12-01T12:00:00.123456789Z");

        // when
        GroupBuy group = GroupBuy.createForPost(id, type, host, post, now);

        // then
        assertThat(group.id()).isEqualTo(id);
        assertThat(group.type()).isEqualTo(type);
        assertThat(group.hostId()).isEqualTo(host);
        assertThat(group.postId()).isEqualTo(post);
        assertThat(group.status()).isEqualTo(GroupStatus.ACTIVE);
        assertThat(group.version()).isNull();
        assertThat(group.createdAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00.123456Z"));
    }

    @Test
    @DisplayName("구독 그룹은 글 생성 경로로 만들 수 없다")
    void rejectsSubscription() {
        // given
        GroupId id = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();

        // when / then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> GroupBuy.createForPost(id, GroupType.SUBSCRIPTION, host, post, Instant.now()));
    }

    @Test
    @DisplayName("공동구매 그룹의 글 식별자는 필수다")
    void rejectsMissingPost() {
        // given
        GroupId id = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());

        // when / then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> GroupBuy.createForPost(id, GroupType.GROUP_BUY, host, null, Instant.now()));
    }
}
