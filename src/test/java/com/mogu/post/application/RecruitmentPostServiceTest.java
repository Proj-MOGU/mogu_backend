package com.mogu.post.application;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.mogu.common.error.BusinessException;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.post.PostId;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostRepository;
import com.mogu.post.infrastructure.PostContentConfig;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;

class RecruitmentPostServiceTest {
    @ParameterizedTest
    @EnumSource(PostType.class)
    @DisplayName("저장이 끝난 뒤 올바른 값의 등록 이벤트를 정확히 한 번 발행한다")
    void publishesOnceAfterSaving(PostType type) {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(true);
        // when
        PostId id = service.createPost(AUTHOR, draft(type, "제목", 2, 1, NOW.plusSeconds(600)));
        // then
        var order = inOrder(repository, publisher);
        order.verify(repository).tryLockAuthor(AUTHOR);
        order.verify(repository).findLatestCreatedAt(AUTHOR);
        order.verify(repository).countCreatedSince(AUTHOR, NOW.minusSeconds(86400));
        order.verify(repository).countRecruiting(AUTHOR, NOW);
        order.verify(repository).existsSameContentSince(eq(AUTHOR), anyString(), eq(NOW.minusSeconds(86400)));
        order.verify(repository).save(any(RecruitmentPost.class));
        order.verify(publisher)
                .publishEvent(new RecruitmentPostCreated(
                        id, AUTHOR, RecruitmentPostCreated.PostType.valueOf(type.name()), NOW));
        verifyNoMoreInteractions(repository, publisher);
    }

    @Test
    @DisplayName("도메인 검증 실패 시 저장과 이벤트 발행을 모두 하지 않는다")
    void doesNotSaveOrPublishOnValidationFailure() {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        // when / then
        assertThatThrownBy(
                        () -> service.createPost(AUTHOR, draft(PostType.GROUP_BUY, "제목", 1, 1, NOW.plusSeconds(600))))
                .isInstanceOf(com.mogu.common.error.BusinessException.class);
        verifyNoInteractions(repository, publisher);
    }

    @Test
    @DisplayName("저장이 실패하면 등록 이벤트를 발행하지 않는다")
    void doesNotPublishOnPersistenceFailure() {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(true);
        doThrow(new IllegalStateException("저장 실패")).when(repository).save(any());
        // when / then
        assertThatThrownBy(() -> service.createPost(AUTHOR, draft())).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(publisher);
    }

    @Test
    @DisplayName("조회 시 고정 시계로 마감 상태를 계산한다")
    void computesStatusUsingInjectedClock() {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var post = RecruitmentPost.create(AUTHOR, draft(), NOW);
        when(repository.findById(post.id())).thenReturn(Optional.of(post));
        var clock = java.time.Clock.fixed(post.deadline(), java.time.ZoneOffset.UTC);
        var service = new RecruitmentPostService(
                repository, mock(ApplicationEventPublisher.class), clock, new PostContentConfig().postContentPolicy());
        // when
        var result = service.getPost(post.id().toString());
        // then
        assertThat(result.status()).isEqualTo(PostStatus.CLOSED);
        assertThat(result.post().status()).isEqualTo(PostStatus.RECRUITING);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"not-a-uuid", "1-1-1-1-1"})
    @DisplayName("잘못된 조회 식별자는 저장소 호출 없이 없는 글 오류로 변환한다")
    void rejectsMalformedIdsAsNotFound(String id) {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        // when / then
        assertThatThrownBy(() -> service.getPost(id))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PostErrorCode.NOT_FOUND));
        verifyNoInteractions(repository, publisher);
    }

    @Test
    @DisplayName("등록 이벤트의 모든 필드는 null을 거부한다")
    void rejectsNullEventFields() {
        // given
        PostId id = PostId.newId();
        var type = RecruitmentPostCreated.PostType.GROUP_BUY;
        // when / then
        assertThatNullPointerException().isThrownBy(() -> new RecruitmentPostCreated(null, AUTHOR, type, NOW));
        assertThatNullPointerException().isThrownBy(() -> new RecruitmentPostCreated(id, null, type, NOW));
        assertThatNullPointerException().isThrownBy(() -> new RecruitmentPostCreated(id, AUTHOR, null, NOW));
        assertThatNullPointerException().isThrownBy(() -> new RecruitmentPostCreated(id, AUTHOR, type, null));
    }

    @ParameterizedTest
    @EnumSource(
            value = PostErrorCode.class,
            names = {"CREATE_TOO_FREQUENT", "DAILY_LIMIT_EXCEEDED", "ACTIVE_LIMIT_EXCEEDED", "DUPLICATED"})
    @DisplayName("각 도배 한도 거절은 저장과 이벤트 발행을 하지 않고 이후 검사도 생략한다")
    void doesNotSaveOrPublishOnLimitFailure(PostErrorCode expected) {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(expected != PostErrorCode.CREATE_TOO_FREQUENT);
        when(repository.countCreatedSince(any(), any()))
                .thenReturn(expected == PostErrorCode.DAILY_LIMIT_EXCEEDED ? 10L : 0L);
        when(repository.countRecruiting(any(), any()))
                .thenReturn(expected == PostErrorCode.ACTIVE_LIMIT_EXCEEDED ? 5L : 0L);
        when(repository.existsSameContentSince(any(), any(), any())).thenReturn(expected == PostErrorCode.DUPLICATED);
        // when / then
        assertThatThrownBy(() -> service.createPost(AUTHOR, draft()))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(expected));
        verify(repository, never()).save(any());
        verifyNoInteractions(publisher);
        if (expected == PostErrorCode.CREATE_TOO_FREQUENT)
            verify(repository, never()).findLatestCreatedAt(any());
        if (expected != PostErrorCode.DUPLICATED)
            verify(repository, never()).existsSameContentSince(any(), any(), any());
        if (expected == PostErrorCode.DAILY_LIMIT_EXCEEDED)
            verify(repository, never()).countRecruiting(any(), any());
    }

    @Test
    @DisplayName("직전 등록 후 59초인 거절은 집계와 저장 및 이벤트 발행을 하지 않는다")
    void rejectsRecentCreationBeforeCounting() {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(true);
        when(repository.findLatestCreatedAt(AUTHOR)).thenReturn(Optional.of(NOW.minusSeconds(59)));
        // when / then
        assertThatThrownBy(() -> service.createPost(AUTHOR, draft()))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.CREATE_TOO_FREQUENT));
        verify(repository).tryLockAuthor(AUTHOR);
        verify(repository).findLatestCreatedAt(AUTHOR);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(publisher);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"title,씨발", "body,010-1234-5678", "productName,소주"})
    @DisplayName("내용 검사 거절은 잠금과 집계를 포함해 저장소 및 이벤트를 호출하지 않는다")
    void rejectsContentBeforeRepositoryAccess(String field, String value) {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var service =
                new RecruitmentPostService(repository, publisher, CLOCK, new PostContentConfig().postContentPolicy());
        // when / then
        assertThatThrownBy(() -> service.createPost(AUTHOR, withText(field, value)))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository, publisher);
    }

    @Test
    @DisplayName("잠금 이후 모든 시간 조건과 이벤트에 마이크로초로 자른 생성 시각을 쓴다")
    void usesTruncatedCreationTimeForEveryLimit() {
        // given
        var repository = mock(RecruitmentPostRepository.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var preciseClock = java.time.Clock.fixed(NOW.plusNanos(789), java.time.ZoneOffset.UTC);
        var service = new RecruitmentPostService(
                repository, publisher, preciseClock, new PostContentConfig().postContentPolicy());
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(true);
        when(repository.findLatestCreatedAt(AUTHOR)).thenReturn(Optional.of(NOW.minusSeconds(60)));
        // when
        var id = service.createPost(AUTHOR, draft());
        // then
        verify(repository).countCreatedSince(AUTHOR, NOW.minusSeconds(86400));
        verify(repository).countRecruiting(AUTHOR, NOW);
        verify(repository).existsSameContentSince(eq(AUTHOR), anyString(), eq(NOW.minusSeconds(86400)));
        verify(publisher)
                .publishEvent(new RecruitmentPostCreated(id, AUTHOR, RecruitmentPostCreated.PostType.GROUP_BUY, NOW));
    }
}
