package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessageType;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.common.auth.MemberId;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 신고/제재 도메인이 신고 접수 전에 호출한다(RS-0002). */
@Service
public class ChatReportQueryService {
    private final ChatRepository repository;

    public ChatReportQueryService(ChatRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ReportableMessageResult findReportableMessage(UUID messageId, MemberId reporterId) {
        var found = repository.findMessage(messageId);
        if (found.isEmpty()) return new ReportableMessageResult.MessageNotFound();
        var message = found.get();
        var member = repository.findActiveMember(message.roomId(), reporterId);
        if (member.isEmpty()) return new ReportableMessageResult.NotRoomMember();
        if (message.seq() <= member.get().firstVisibleSeq()) return new ReportableMessageResult.MessageNotFound();
        if (message.type() == ChatMessageType.SYSTEM) return new ReportableMessageResult.SystemMessage();
        var room = repository.findRoom(message.roomId()).orElseThrow();
        return new ReportableMessageResult.Reportable(
                message.id(),
                message.senderId(),
                room.groupId(),
                message.type(),
                message.content(),
                List.of(),
                message.sentAt());
    }
}
