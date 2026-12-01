package com.mogu.post.domain;

import java.util.Optional;
import java.util.UUID;

public interface RecruitmentPostRepository {
    void save(RecruitmentPost post);

    Optional<RecruitmentPost> findById(UUID id);
}
