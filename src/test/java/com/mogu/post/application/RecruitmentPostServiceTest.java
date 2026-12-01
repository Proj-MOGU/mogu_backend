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
        var service = new RecruitmentPostService(repository, publisher, CLOCK);
        // when
        PostId id = service.createPost(AUTHOR, draft(type, "제목", 2, 1, NOW.plusSeconds(600)));
        // then
        var order = inOrder(repository, publisher);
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
        var service = new RecruitmentPostService(repository, publisher, CLOCK);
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
        var service = new RecruitmentPostService(repository, publisher, CLOCK);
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
        var service = new RecruitmentPostService(repository, mock(ApplicationEventPublisher.class), clock);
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
        var service = new RecruitmentPostService(repository, publisher, CLOCK);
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
}
