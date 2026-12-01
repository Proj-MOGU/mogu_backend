package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessageType;
import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 신고/제재 도메인이 신고 접수 전에 호출한다(RS-0002). */
public sealed interface ReportableMessageResult {
    record Reportable(
            UUID messageId,
            MemberId senderId,
            GroupId groupId,
            ChatMessageType type,
            String content,
            List<String> imageObjectKeys,
            Instant sentAt)
            implements ReportableMessageResult {
        public Reportable {
            imageObjectKeys = List.copyOf(imageObjectKeys);
        }
    }

    record MessageNotFound() implements ReportableMessageResult {}

    record NotRoomMember() implements ReportableMessageResult {}

    record SystemMessage() implements ReportableMessageResult {}
}
