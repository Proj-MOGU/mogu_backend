package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatMessageService {
    private final ChatRepository repository;

    public ChatMessageService(ChatRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public SendMessageResult send(UUID roomId, MemberId memberId, UUID key, String content) {
        ChatRoom room = repository
                .findLockedRoom(roomId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_ROOM_NOT_FOUND));
        getActiveMember(roomId, memberId);
        var existing = repository.findMessage(roomId, memberId, key);
        if (existing.isPresent()) return new SendMessageResult(existing.get(), false);
        if (!room.isOpen()) throw new BusinessException(ChatErrorCode.CHAT_ROOM_CLOSED);
        ChatMessage message = ChatMessage.text(roomId, room.nextSeq(), memberId, content, key, Instant.now());
        repository.updateRoom(room);
        repository.insertMessage(message);
        return new SendMessageResult(message, true);
    }

    @Transactional(readOnly = true)
    public List<ChatMessage> getMessages(UUID roomId, MemberId memberId, Long afterSeq, Long beforeSeq, int size) {
        if (afterSeq != null && beforeSeq != null) {
            throw new BusinessException(ChatErrorCode.CHAT_INVALID_MESSAGE_RANGE);
        }
        repository.findRoom(roomId).orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_ROOM_NOT_FOUND));
        ChatRoomMember member = getActiveMember(roomId, memberId);
        return repository.findMessages(roomId, member.firstVisibleSeq(), afterSeq, beforeSeq, size);
    }

    @Transactional(readOnly = true)
    public List<ChatRoom> getRooms(MemberId memberId) {
        return repository.findActiveRooms(memberId);
    }

    private ChatRoomMember getActiveMember(UUID roomId, MemberId memberId) {
        return repository
                .findActiveMember(roomId, memberId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_NOT_ROOM_MEMBER));
    }
}
