package com.mogu.post.application;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostDraft;
import com.mogu.post.domain.RecruitmentPostRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecruitmentPostService {
    private final RecruitmentPostRepository repository;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public RecruitmentPostService(
            RecruitmentPostRepository repository,
            ApplicationEventPublisher publisher,
            @Qualifier("postClock") Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public UUID createPost(MemberId authorId, RecruitmentPostDraft draft) {
        RecruitmentPost post = RecruitmentPost.create(authorId, draft, clock.instant());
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
        if (postId == null
                || !postId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new BusinessException(PostErrorCode.NOT_FOUND);
        RecruitmentPost post = repository
                .findById(UUID.fromString(postId))
                .filter(value -> value.deletedAt() == null)
                .orElseThrow(() -> new BusinessException(PostErrorCode.NOT_FOUND));
        return new RecruitmentPostResult(post, post.statusAt(clock.instant()));
    }
}
