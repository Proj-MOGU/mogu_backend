package com.mogu.post.application;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.post.PostId;
import com.mogu.post.domain.PostContentPolicy;
import com.mogu.post.domain.PostCreationLimits;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostDraft;
import com.mogu.post.domain.RecruitmentPostRepository;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecruitmentPostService {
    private final RecruitmentPostRepository repository;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;
    private final PostContentPolicy contentPolicy;

    public RecruitmentPostService(
            RecruitmentPostRepository repository,
            ApplicationEventPublisher publisher,
            @Qualifier("postClock") Clock clock,
            PostContentPolicy contentPolicy) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
        this.contentPolicy = contentPolicy;
    }

    @Transactional
    public PostId createPost(MemberId authorId, RecruitmentPostDraft draft) {
        RecruitmentPost post = RecruitmentPost.create(authorId, draft, clock.instant());
        contentPolicy.validate(post);
        var now = post.createdAt();
        if (!repository.tryLockAuthor(authorId)) throw new BusinessException(PostErrorCode.CREATE_TOO_FREQUENT);
        if (repository
                .findLatestCreatedAt(authorId)
                .filter(latest -> now.isBefore(latest.plus(PostCreationLimits.INTERVAL)))
                .isPresent()) {
            throw new BusinessException(PostErrorCode.CREATE_TOO_FREQUENT);
        }
        var since = now.minus(PostCreationLimits.WINDOW);
        if (repository.countCreatedSince(authorId, since) >= PostCreationLimits.DAILY) {
            throw new BusinessException(PostErrorCode.DAILY_LIMIT_EXCEEDED);
        }
        if (repository.countRecruiting(authorId, now) >= PostCreationLimits.RECRUITING) {
            throw new BusinessException(PostErrorCode.ACTIVE_LIMIT_EXCEEDED);
        }
        if (repository.existsSameContentSince(authorId, post.contentFingerprint(), since)) {
            throw new BusinessException(PostErrorCode.DUPLICATED);
        }
        repository.save(post);
        publisher.publishEvent(new RecruitmentPostCreated(
                post.id(),
                post.authorId(),
                RecruitmentPostCreated.PostType.valueOf(post.type().name()),
                post.createdAt()));
        return post.id();
    }

    @Transactional(readOnly = true)
    public RecruitmentPostResult getPost(String postId) {
        PostId id;
        try {
            id = PostId.from(postId);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(PostErrorCode.NOT_FOUND);
        }
        RecruitmentPost post = repository
                .findById(id)
                .filter(value -> value.deletedAt() == null)
                .orElseThrow(() -> new BusinessException(PostErrorCode.NOT_FOUND));
        return new RecruitmentPostResult(post, post.statusAt(clock.instant()));
    }
}
