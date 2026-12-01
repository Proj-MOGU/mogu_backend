package com.mogu.common.event;

import com.mogu.common.auth.MemberId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.util.Objects;

/** 게시글팀 발행, 공구 그룹팀 구독: 모집 글이 등록되었다(공동구매·배달). 같은 트랜잭션에서 받는다(AUTH-0009). */
public record RecruitmentPostCreated(PostId postId, MemberId authorId, PostType type, Instant createdAt) {
    public RecruitmentPostCreated {
        Objects.requireNonNull(postId);
        Objects.requireNonNull(authorId);
        Objects.requireNonNull(type);
        Objects.requireNonNull(createdAt);
    }

    public enum PostType {
        GROUP_BUY,
        DELIVERY,
        SUBSCRIPTION
    }
}
