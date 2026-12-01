package com.mogu.groupbuy.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.EndReason;
import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationRole;
import com.mogu.groupbuy.domain.ParticipationStatus;
import com.mogu.groupbuy.domain.PaymentState;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ParticipationMapperTest {
    private final ParticipationMapper mapper = new ParticipationMapper();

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
        var source = new ParticipationJpaEntity(
                id,
                group,
                member,
                nullable ? null : post,
                "MEMBER",
                nullable ? "ACTIVE" : "ENDED",
                "PAID",
                nullable ? null : "LEFT",
                time,
                nullable ? null : 7L);

        // when
        var result = mapper.toDomain(source);

        // then
        assertThat(result.id()).isEqualTo(id);
        assertThat(result.groupId()).isEqualTo(new GroupId(group));
        assertThat(result.memberId()).isEqualTo(new MemberId(member));
        assertThat(result.joinedPostId()).isEqualTo(nullable ? null : new PostId(post));
        assertThat(result.role()).isEqualTo(ParticipationRole.MEMBER);
        assertThat(result.status()).isEqualTo(nullable ? ParticipationStatus.ACTIVE : ParticipationStatus.ENDED);
        assertThat(result.paymentState()).isEqualTo(PaymentState.PAID);
        assertThat(result.endReason()).isEqualTo(nullable ? null : EndReason.LEFT);
        assertThat(result.createdAt()).isEqualTo(time);
        assertThat(result.version()).isEqualTo(nullable ? null : 7L);
        assertThat(result.pendingEvents()).isEmpty();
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
        var source = Participation.reconstitute(
                id,
                new GroupId(group),
                new MemberId(member),
                nullable ? null : new PostId(post),
                ParticipationRole.MEMBER,
                nullable ? ParticipationStatus.ACTIVE : ParticipationStatus.ENDED,
                PaymentState.PAID,
                nullable ? null : EndReason.LEFT,
                time,
                nullable ? null : 7L);

        // when
        var result = mapper.toJpaEntity(source);

        // then
        assertThat(result.id()).isEqualTo(id);
        assertThat(result.groupId()).isEqualTo(group);
        assertThat(result.memberId()).isEqualTo(member);
        assertThat(result.joinedPostId()).isEqualTo(nullable ? null : post);
        assertThat(result.role()).isEqualTo("MEMBER");
        assertThat(result.status()).isEqualTo(nullable ? "ACTIVE" : "ENDED");
        assertThat(result.paymentState()).isEqualTo("PAID");
        assertThat(result.endReason()).isEqualTo(nullable ? null : "LEFT");
        assertThat(result.createdAt()).isEqualTo(time);
        assertThat(result.version()).isEqualTo(nullable ? null : 7L);
    }
}
