package com.mogu.post.domain;

import com.mogu.common.post.PostId;
import java.util.Optional;

public interface RecruitmentPostRepository {
    void save(RecruitmentPost post);

    Optional<RecruitmentPost> findById(PostId id);
}
