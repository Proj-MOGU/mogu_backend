package com.mogu.chat.infrastructure;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageReport;
import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;

final class ChatMapper {
    ChatRoom toDomain(ChatRoomJpaEntity entity) {
        return ChatRoom.reconstitute(
                entity.id,
                new GroupId(entity.groupId),
                entity.status,
                entity.lastSeq,
                entity.createdAt,
                entity.closedAt);
    }

    ChatRoomJpaEntity toJpaEntity(ChatRoom room) {
        var entity = new ChatRoomJpaEntity();
        entity.id = room.id();
        entity.groupId = room.groupId().value();
        entity.createdAt = room.createdAt();
        update(room, entity);
        return entity;
    }

    void update(ChatRoom room, ChatRoomJpaEntity entity) {
        entity.status = room.status();
        entity.lastSeq = room.lastSeq();
        entity.closedAt = room.closedAt();
    }

    ChatRoomMember toDomain(ChatRoomMemberJpaEntity entity) {
        return new ChatRoomMember(
                entity.id,
                entity.roomId,
                new MemberId(entity.memberId),
                entity.firstVisibleSeq,
                entity.joinedAt,
                entity.leftAt);
    }

    ChatRoomMemberJpaEntity toJpaEntity(ChatRoomMember member) {
        var entity = new ChatRoomMemberJpaEntity();
        entity.id = member.id();
        entity.roomId = member.roomId();
        entity.memberId = member.memberId().value();
        entity.firstVisibleSeq = member.firstVisibleSeq();
        entity.joinedAt = member.joinedAt();
        entity.leftAt = member.leftAt();
        return entity;
    }

    ChatMessage toDomain(ChatMessageJpaEntity entity) {
        return new ChatMessage(
                entity.id,
                entity.roomId,
                entity.seq,
                entity.senderId == null ? null : new MemberId(entity.senderId),
                entity.type,
                entity.content,
                entity.clientMessageKey,
                entity.sentAt,
                entity.hiddenForAll);
    }

    ChatMessageJpaEntity toJpaEntity(ChatMessage message) {
        var entity = new ChatMessageJpaEntity();
        entity.id = message.id();
        entity.roomId = message.roomId();
        entity.seq = message.seq();
        entity.senderId = message.senderId() == null ? null : message.senderId().value();
        entity.type = message.type();
        entity.content = message.content();
        entity.clientMessageKey = message.clientMessageKey();
        entity.sentAt = message.sentAt();
        entity.hiddenForAll = message.hiddenForAll();
        return entity;
    }

    ChatMessageReport toDomain(ChatMessageReportJpaEntity entity) {
        return new ChatMessageReport(
                entity.id,
                entity.reportId,
                entity.messageId,
                new MemberId(entity.reporterId),
                entity.status,
                entity.createdAt,
                entity.updatedAt);
    }

    ChatMessageReportJpaEntity toJpaEntity(ChatMessageReport report) {
        var entity = new ChatMessageReportJpaEntity();
        entity.id = report.id();
        entity.reportId = report.reportId();
        entity.messageId = report.messageId();
        entity.reporterId = report.reporterId().value();
        entity.status = report.status();
        entity.createdAt = report.createdAt();
        entity.updatedAt = report.updatedAt();
        return entity;
    }
}
