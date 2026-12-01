package com.mogu.post.application;

import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.RecruitmentPost;

public record RecruitmentPostResult(RecruitmentPost post, PostStatus status) {}
