package com.mogu.common.event;

import com.mogu.common.auth.MemberId;
import java.util.Objects;

/** 신고팀 발행, 게시글팀 구독: 회원의 글 작성 제한을 기한 전에 해제한다. 같은 트랜잭션에서 받는다(AUTH-0009). */
public record MemberPostingRestrictionLifted(MemberId memberId) {
    public MemberPostingRestrictionLifted {
        Objects.requireNonNull(memberId);
    }
}
