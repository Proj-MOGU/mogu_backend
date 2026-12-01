package com.mogu.member.application;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.mogu.member.domain.ProfileImageCleanupRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileImageCleanupJobTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456789Z");
    private static final Instant DB_NOW = NOW.truncatedTo(ChronoUnit.MICROS);
    private final ProfileImageCleanupRepository repository = mock(ProfileImageCleanupRepository.class);
    private final ProfileImageCleanupService cleanup = mock(ProfileImageCleanupService.class);

    @Test
    @DisplayName("설정한 배치 크기와 회원 시계를 사용해 조회한 키를 순서대로 정리한다")
    void usesConfiguredBatchAndMemberClock() {
        // given
        MemberProperties properties =
                new MemberProperties(null, new MemberProperties.ProfileImage(null, null, null, null, null, 3, true));
        when(repository.findDueKeys(DB_NOW, 3)).thenReturn(List.of("first", "second", "third"));
        ProfileImageCleanupJob job =
                new ProfileImageCleanupJob(repository, cleanup, properties, Clock.fixed(NOW, ZoneOffset.UTC));
        // when
        job.run();
        // then
        var order = inOrder(repository, cleanup);
        order.verify(repository).findDueKeys(DB_NOW, 3);
        order.verify(cleanup).cleanup("first");
        order.verify(cleanup).cleanup("second");
        order.verify(cleanup).cleanup("third");
        verifyNoMoreInteractions(repository, cleanup);
    }

    @Test
    @DisplayName("키 하나의 저장소 삭제가 실패해도 다음 키의 정리를 계속한다")
    void continuesAfterOneKeyFails() {
        // given
        when(repository.findDueKeys(DB_NOW, 50)).thenReturn(List.of("first", "failing", "last"));
        doThrow(new ProfileImageStorageException()).when(cleanup).cleanup("failing");
        ProfileImageCleanupJob job = defaultJob();
        // when
        job.run();
        // then
        var order = inOrder(cleanup);
        order.verify(cleanup).cleanup("first");
        order.verify(cleanup).cleanup("failing");
        order.verify(cleanup).postpone("failing", DB_NOW.plusSeconds(300));
        order.verify(cleanup).cleanup("last");
        verifyNoMoreInteractions(cleanup);
    }

    @Test
    @DisplayName("기한이 지난 키가 없으면 정리 서비스를 호출하지 않는다")
    void skipsEmptyBatch() {
        // given
        when(repository.findDueKeys(DB_NOW, 50)).thenReturn(List.of());
        // when
        defaultJob().run();
        // then
        verify(repository).findDueKeys(DB_NOW, 50);
        verifyNoInteractions(cleanup);
    }

    @Test
    @DisplayName("실패 키는 설정한 정리 간격의 다섯 배 뒤로 미룬다")
    void postponesFailureUsingConfiguredInterval() {
        // given
        MemberProperties properties = new MemberProperties(
                null,
                new MemberProperties.ProfileImage(null, null, null, null, java.time.Duration.ofSeconds(7), 2, true));
        when(repository.findDueKeys(DB_NOW, 2)).thenReturn(List.of("failing", "next"));
        doThrow(new ProfileImageStorageException()).when(cleanup).cleanup("failing");
        ProfileImageCleanupJob job =
                new ProfileImageCleanupJob(repository, cleanup, properties, Clock.fixed(NOW, ZoneOffset.UTC));
        // when
        job.run();
        // then
        var order = inOrder(cleanup);
        order.verify(cleanup).cleanup("failing");
        order.verify(cleanup).postpone("failing", DB_NOW.plusSeconds(35));
        order.verify(cleanup).cleanup("next");
        verifyNoMoreInteractions(cleanup);
    }

    @Test
    @DisplayName("실패 키의 재시도 시각 갱신도 실패하면 다음 키 정리를 계속한다")
    void continuesWhenPostponementAlsoFails() {
        // given
        when(repository.findDueKeys(DB_NOW, 50)).thenReturn(List.of("failing", "next"));
        doThrow(new ProfileImageStorageException()).when(cleanup).cleanup("failing");
        doThrow(new IllegalStateException("database unavailable"))
                .when(cleanup)
                .postpone("failing", DB_NOW.plusSeconds(300));
        // when
        defaultJob().run();
        // then
        var order = inOrder(cleanup);
        order.verify(cleanup).cleanup("failing");
        order.verify(cleanup).postpone("failing", DB_NOW.plusSeconds(300));
        order.verify(cleanup).cleanup("next");
        verifyNoMoreInteractions(cleanup);
    }

    private ProfileImageCleanupJob defaultJob() {
        return new ProfileImageCleanupJob(
                repository, cleanup, new MemberProperties(null), Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
