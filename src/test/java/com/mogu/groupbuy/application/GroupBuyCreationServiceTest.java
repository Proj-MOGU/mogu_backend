package com.mogu.groupbuy.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mogu.common.auth.MemberId;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.event.RecruitmentPostCreated.PostType;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupBuyRepository;
import com.mogu.groupbuy.domain.GroupType;
import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;

class GroupBuyCreationServiceTest {
    @ParameterizedTest
    @EnumSource(
            value = PostType.class,
            names = {"GROUP_BUY", "DELIVERY"})
    @DisplayName("새 글의 그룹과 방장 참여에 발생 시각과 시계의 기록 시각을 전달한다")
    void savesGroupAndHostWithClock(PostType type) {
        // given
        GroupBuyRepository groups = mock(GroupBuyRepository.class);
        ParticipationRepository participations = mock(ParticipationRepository.class);
        Instant recorded = Instant.parse("2026-12-01T12:05:00.987654321Z");
        var service = new GroupBuyCreationService(groups, participations, Clock.fixed(recorded, ZoneOffset.UTC));
        var event = recruitment(type);

        // when
        service.createForRecruitmentPost(event);

        // then
        var groupCaptor = ArgumentCaptor.forClass(GroupBuy.class);
        var hostCaptor = ArgumentCaptor.forClass(Participation.class);
        verify(groups).save(groupCaptor.capture());
        verify(participations).save(hostCaptor.capture());
        GroupBuy group = groupCaptor.getValue();
        Participation host = hostCaptor.getValue();
        assertThat(group.type()).isEqualTo(GroupType.valueOf(type.name()));
        assertThat(group.postId()).isEqualTo(event.postId());
        assertThat(group.hostId()).isEqualTo(event.authorId());
        assertThat(group.createdAt()).isEqualTo(event.createdAt().truncatedTo(ChronoUnit.MICROS));
        assertThat(host.groupId()).isEqualTo(group.id());
        assertThat(host.memberId()).isEqualTo(event.authorId());
        assertThat(host.pendingEvents()).hasSize(1);
        assertThat(host.pendingEvents().getFirst().occurredAt()).isEqualTo(group.createdAt());
        assertThat(host.pendingEvents().getFirst().recordedAt()).isEqualTo(recorded.truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    @DisplayName("이미 처리한 글은 참여를 다시 만들지 않는다")
    void ignoresExistingPost() {
        // given
        GroupBuyRepository groups = mock(GroupBuyRepository.class);
        ParticipationRepository participations = mock(ParticipationRepository.class);
        var event = recruitment(PostType.GROUP_BUY);
        when(groups.existsByPostId(event.postId())).thenReturn(true);
        var service = new GroupBuyCreationService(groups, participations, Clock.systemUTC());

        // when
        service.createForRecruitmentPost(event);

        // then
        verify(groups).existsByPostId(event.postId());
        org.mockito.Mockito.verifyNoMoreInteractions(groups);
        verifyNoInteractions(participations);
    }

    @Test
    @DisplayName("구독은 저장소를 호출하지 않는다")
    void skipsSubscription() {
        // given
        GroupBuyRepository groups = mock(GroupBuyRepository.class);
        ParticipationRepository participations = mock(ParticipationRepository.class);
        var service = new GroupBuyCreationService(groups, participations, Clock.systemUTC());
        var event = recruitment(PostType.SUBSCRIPTION);

        // when
        service.createForRecruitmentPost(event);

        // then
        verifyNoInteractions(groups, participations);
    }

    @Test
    @DisplayName("잠금 예외와 데이터베이스 예외는 감싸거나 숨기지 않는다")
    void propagatesDatabaseFailuresUnchanged() {
        // given
        var event = recruitment(PostType.GROUP_BUY);
        for (RuntimeException failure : new RuntimeException[] {
            new PessimisticLockingFailureException("lock"),
            new CannotAcquireLockException("lock"),
            new DataIntegrityViolationException("constraint")
        }) {
            GroupBuyRepository groups = mock(GroupBuyRepository.class);
            ParticipationRepository participations = mock(ParticipationRepository.class);
            doThrow(failure).when(participations).save(any());
            var service = new GroupBuyCreationService(groups, participations, Clock.systemUTC());

            // when / then
            assertThatThrownBy(() -> service.createForRecruitmentPost(event)).isSameAs(failure);
        }
    }

    private RecruitmentPostCreated recruitment(PostType type) {
        return new RecruitmentPostCreated(
                PostId.newId(), new MemberId(UUID.randomUUID()), type, Instant.parse("2026-12-01T12:00:00.123456789Z"));
    }
}
