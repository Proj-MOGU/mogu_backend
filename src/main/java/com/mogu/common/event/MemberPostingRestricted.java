package com.mogu.common.event;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.Objects;

/** 신고팀 발행, 게시글팀 구독: 회원의 새 모집 글 등록을 until까지 막는다. 받을 때마다 until을 덮어쓴다. 같은 트랜잭션에서 받는다(AUTH-0009). */
public record MemberPostingRestricted(MemberId memberId, Instant until) {
    public MemberPostingRestricted {
        Objects.requireNonNull(memberId);
        Objects.requireNonNull(until);
    }
}
