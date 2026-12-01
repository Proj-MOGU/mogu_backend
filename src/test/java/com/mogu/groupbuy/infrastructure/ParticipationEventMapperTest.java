package com.mogu.groupbuy.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.ActorType;
import com.mogu.groupbuy.domain.ParticipationEvent;
import com.mogu.groupbuy.domain.ParticipationEventType;
import com.mogu.groupbuy.domain.ParticipationStatus;
import com.mogu.groupbuy.domain.PaymentState;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ParticipationEventMapperTest {
    private final ParticipationEventMapper mapper = new ParticipationEventMapper();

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
        UUID participation = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID disposition = UUID.randomUUID();
        UUID report1 = UUID.randomUUID();
        UUID report2 = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        UUID cause = UUID.randomUUID();
        Instant recorded = Instant.parse("2026-12-01T12:01:00.987654Z");
        var source = new ParticipationEventJpaEntity(
                id,
                participation,
                group,
                member,
                "HOST_JOINED",
                nullable ? null : "PENDING_APPROVAL",
                "ACTIVE",
                nullable ? null : "UNPAID",
                "NOT_REQUIRED",
                time,
                recorded,
                "DOMAIN_EVENT",
                nullable ? null : actor,
                nullable ? null : post,
                nullable ? null : disposition,
                nullable ? new UUID[0] : new UUID[] {report1, report2},
                nullable ? null : payment,
                nullable ? null : cause,
                nullable ? null : "REASON",
                nullable ? null : "상세 근거");

        // when
        var result = mapper.toDomain(source);

        // then
        assertThat(result.id()).isEqualTo(id);
        assertThat(result.participationId()).isEqualTo(participation);
        assertThat(result.groupId()).isEqualTo(new GroupId(group));
        assertThat(result.memberId()).isEqualTo(new MemberId(member));
        assertThat(result.type()).isEqualTo(ParticipationEventType.HOST_JOINED);
        assertThat(result.fromStatus()).isEqualTo(nullable ? null : ParticipationStatus.PENDING_APPROVAL);
        assertThat(result.toStatus()).isEqualTo(ParticipationStatus.ACTIVE);
        assertThat(result.fromPaymentState()).isEqualTo(nullable ? null : PaymentState.UNPAID);
        assertThat(result.toPaymentState()).isEqualTo(PaymentState.NOT_REQUIRED);
        assertThat(result.occurredAt()).isEqualTo(time);
        assertThat(result.recordedAt()).isEqualTo(recorded);
        assertThat(result.actorType()).isEqualTo(ActorType.DOMAIN_EVENT);
        assertThat(result.actorId()).isEqualTo(nullable ? null : actor);
        assertThat(result.postId()).isEqualTo(nullable ? null : new PostId(post));
        assertThat(result.dispositionId()).isEqualTo(nullable ? null : disposition);
        assertThat(result.reportIds()).isEqualTo(nullable ? List.of() : List.of(report1, report2));
        assertThat(result.paymentId()).isEqualTo(nullable ? null : payment);
        assertThat(result.causeEventId()).isEqualTo(nullable ? null : cause);
        assertThat(result.reasonCode()).isEqualTo(nullable ? null : "REASON");
        assertThat(result.reasonDetail()).isEqualTo(nullable ? null : "상세 근거");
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
        UUID participation = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID disposition = UUID.randomUUID();
        UUID report1 = UUID.randomUUID();
        UUID report2 = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        UUID cause = UUID.randomUUID();
        Instant recorded = Instant.parse("2026-12-01T12:01:00.987654Z");
        var source = new ParticipationEvent(
                id,
                participation,
                new GroupId(group),
                new MemberId(member),
                ParticipationEventType.HOST_JOINED,
                nullable ? null : ParticipationStatus.PENDING_APPROVAL,
                ParticipationStatus.ACTIVE,
                nullable ? null : PaymentState.UNPAID,
                PaymentState.NOT_REQUIRED,
                time,
                recorded,
                ActorType.DOMAIN_EVENT,
                nullable ? null : actor,
                nullable ? null : new PostId(post),
                nullable ? null : disposition,
                nullable ? List.of() : List.of(report1, report2),
                nullable ? null : payment,
                nullable ? null : cause,
                nullable ? null : "REASON",
                nullable ? null : "상세 근거");

        // when
        var result = mapper.toJpaEntity(source);

        // then
        assertThat(result.id()).isEqualTo(id);
        assertThat(result.participationId()).isEqualTo(participation);
        assertThat(result.groupId()).isEqualTo(group);
        assertThat(result.memberId()).isEqualTo(member);
        assertThat(result.eventType()).isEqualTo("HOST_JOINED");
        assertThat(result.fromStatus()).isEqualTo(nullable ? null : "PENDING_APPROVAL");
        assertThat(result.toStatus()).isEqualTo("ACTIVE");
        assertThat(result.fromPaymentState()).isEqualTo(nullable ? null : "UNPAID");
        assertThat(result.toPaymentState()).isEqualTo("NOT_REQUIRED");
        assertThat(result.occurredAt()).isEqualTo(time);
        assertThat(result.recordedAt()).isEqualTo(recorded);
        assertThat(result.actorType()).isEqualTo("DOMAIN_EVENT");
        assertThat(result.actorId()).isEqualTo(nullable ? null : actor);
        assertThat(result.postId()).isEqualTo(nullable ? null : post);
        assertThat(result.dispositionId()).isEqualTo(nullable ? null : disposition);
        assertThat(result.reportIds()).containsExactly(nullable ? new UUID[0] : new UUID[] {report1, report2});
        assertThat(result.paymentId()).isEqualTo(nullable ? null : payment);
        assertThat(result.causeEventId()).isEqualTo(nullable ? null : cause);
        assertThat(result.reasonCode()).isEqualTo(nullable ? null : "REASON");
        assertThat(result.reasonDetail()).isEqualTo(nullable ? null : "상세 근거");
    }
}
