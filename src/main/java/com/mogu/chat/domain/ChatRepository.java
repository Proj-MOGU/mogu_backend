package com.mogu.chat.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRepository {
    void insertRoomIfAbsent(ChatRoom room);

    Optional<ChatRoom> findRoom(UUID roomId);

    Optional<ChatRoom> findLockedRoom(UUID roomId);

    Optional<ChatRoom> findLockedRoomByGroupId(GroupId groupId);

    void updateRoom(ChatRoom room);

    Optional<ChatRoomMember> findActiveMember(UUID roomId, MemberId memberId);

    void insertMember(ChatRoomMember member);

    void updateMember(ChatRoomMember member);

    List<ChatRoom> findActiveRooms(MemberId memberId);

    Optional<ChatMessage> findMessage(UUID roomId, MemberId senderId, UUID key);

    void insertMessage(ChatMessage message);

    List<ChatMessage> findMessages(UUID roomId, long firstVisibleSeq, Long afterSeq, Long beforeSeq, int size);
}
