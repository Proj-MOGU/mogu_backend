package com.mogu.groupbuy.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ParticipationTest {
    @Test
    @DisplayName("방장 참여는 활성 상태와 방장 참여 사건 한 건을 함께 만든다")
    void joinsHostWithOneEvent() {
        // given
        UUID id = UUID.randomUUID();
        GroupId group = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();
        Instant occurred = Instant.parse("2026-12-01T12:00:00.123456789Z");
        Instant recorded = Instant.parse("2026-12-01T12:01:00.987654999Z");

        // when
        Participation participation = Participation.joinAsHost(id, group, host, post, occurred, recorded);

        // then
        assertThat(participation.id()).isEqualTo(id);
        assertThat(participation.groupId()).isEqualTo(group);
        assertThat(participation.memberId()).isEqualTo(host);
        assertThat(participation.joinedPostId()).isEqualTo(post);
        assertThat(participation.role()).isEqualTo(ParticipationRole.HOST);
        assertThat(participation.status()).isEqualTo(ParticipationStatus.ACTIVE);
        assertThat(participation.paymentState()).isEqualTo(PaymentState.NOT_REQUIRED);
        assertThat(participation.endReason()).isNull();
        assertThat(participation.version()).isNull();
        assertThat(participation.createdAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00.123456Z"));
        assertThat(participation.pendingEvents()).hasSize(1);
        ParticipationEvent event = participation.pendingEvents().getFirst();
        assertThat(event.id()).isNotNull();
        assertThat(event.participationId()).isEqualTo(id);
        assertThat(event.groupId()).isEqualTo(group);
        assertThat(event.memberId()).isEqualTo(host);
        assertThat(event.type()).isEqualTo(ParticipationEventType.HOST_JOINED);
        assertThat(event.fromStatus()).isNull();
        assertThat(event.toStatus()).isEqualTo(ParticipationStatus.ACTIVE);
        assertThat(event.fromPaymentState()).isNull();
        assertThat(event.toPaymentState()).isEqualTo(PaymentState.NOT_REQUIRED);
        assertThat(event.occurredAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00.123456Z"));
        assertThat(event.recordedAt()).isEqualTo(Instant.parse("2026-12-01T12:01:00.987654Z"));
        assertThat(event.actorType()).isEqualTo(ActorType.DOMAIN_EVENT);
        assertThat(event.actorId()).isEqualTo(host.value());
        assertThat(event.postId()).isEqualTo(post);
        assertThat(event.dispositionId()).isNull();
        assertThat(event.reportIds()).isEmpty();
        assertThat(event.paymentId()).isNull();
        assertThat(event.causeEventId()).isNull();
        assertThat(event.reasonCode()).isNull();
        assertThat(event.reasonDetail()).isNull();
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> participation.pendingEvents().clear());
    }

    @Test
    @DisplayName("방장은 미결제 상태로 복원할 수 없다")
    void rejectsUnpaidHost() {
        // given / when / then
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> restore(ParticipationRole.HOST, ParticipationStatus.ACTIVE, PaymentState.UNPAID, null));
    }

    @Test
    @DisplayName("일반 참여자는 결제 대상 아님 상태로 복원할 수 없다")
    void rejectsNonPayingMember() {
        // given / when / then
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        restore(ParticipationRole.MEMBER, ParticipationStatus.ACTIVE, PaymentState.NOT_REQUIRED, null));
    }

    @Test
    @DisplayName("종료 참여에는 종료 사유가 필수다")
    void rejectsEndedWithoutReason() {
        // given / when / then
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> restore(ParticipationRole.MEMBER, ParticipationStatus.ENDED, PaymentState.UNPAID, null));
    }

    @Test
    @DisplayName("활성 참여에는 종료 사유가 없어야 한다")
    void rejectsActiveWithReason() {
        // given / when / then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> restore(
                        ParticipationRole.MEMBER, ParticipationStatus.ACTIVE, PaymentState.UNPAID, EndReason.LEFT));
    }

    @Test
    @DisplayName("복원한 참여에는 미저장 사건이 없다")
    void restoresWithoutEvents() {
        // given / when
        Participation participation =
                restore(ParticipationRole.MEMBER, ParticipationStatus.ENDED, PaymentState.PAID, EndReason.LEFT);

        // then
        assertThat(participation.pendingEvents()).isEmpty();
    }

    @Test
    @DisplayName("사건의 신고 목록은 방어적으로 복사된다")
    void protectsReportIds() {
        // given
        UUID reportId = UUID.randomUUID();
        List<UUID> reports = new ArrayList<>(List.of(reportId));
        Instant now = Instant.now();

        // when
        ParticipationEvent event = new ParticipationEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new GroupId(UUID.randomUUID()),
                new MemberId(UUID.randomUUID()),
                ParticipationEventType.HOST_JOINED,
                null,
                ParticipationStatus.ACTIVE,
                null,
                PaymentState.NOT_REQUIRED,
                now,
                now,
                ActorType.DOMAIN_EVENT,
                null,
                null,
                null,
                reports,
                null,
                null,
                null,
                null);
        reports.clear();

        // then
        assertThat(event.reportIds()).containsExactly(reportId);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> event.reportIds().clear());
    }

    private Participation restore(
            ParticipationRole role, ParticipationStatus status, PaymentState paymentState, EndReason reason) {
        return Participation.reconstitute(
                UUID.randomUUID(),
                new GroupId(UUID.randomUUID()),
                new MemberId(UUID.randomUUID()),
                null,
                role,
                status,
                paymentState,
                reason,
                Instant.now(),
                0L);
    }
}
