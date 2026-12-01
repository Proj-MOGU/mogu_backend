package com.mogu.common.event;

import com.mogu.common.auth.MemberId;
import java.util.Objects;
import java.util.UUID;

/** 신고팀 발행, 채팅팀 구독: 채팅 메시지 신고가 접수되었다. 같은 트랜잭션에서 받는다(AUTH-0009). */
public record ChatMessageReported(UUID reportId, UUID messageId, MemberId reporterId) {
    public ChatMessageReported {
        Objects.requireNonNull(reportId);
        Objects.requireNonNull(messageId);
        Objects.requireNonNull(reporterId);
    }
}
