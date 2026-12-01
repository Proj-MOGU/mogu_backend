package com.mogu.post.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.util.Optional;

public interface RecruitmentPostRepository {
    boolean tryLockAuthor(MemberId authorId);

    Optional<Instant> findLatestCreatedAt(MemberId authorId);

    long countCreatedSince(MemberId authorId, Instant since);

    long countRecruiting(MemberId authorId, Instant now);

    boolean existsSameContentSince(MemberId authorId, String fingerprint, Instant since);

    void save(RecruitmentPost post);

    Optional<RecruitmentPost> findById(PostId id);
}
