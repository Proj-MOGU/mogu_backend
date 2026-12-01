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
        if (existing.isPresent()) {
            ChatMessage message = existing.get();
            boolean personallyHidden = repository
                    .findPersonallyHiddenMessageIds(List.of(message.id()), memberId)
                    .contains(message.id());
            return new SendMessageResult(ChatMessageResult.from(message, personallyHidden), false);
        }
        if (!room.isOpen()) throw new BusinessException(ChatErrorCode.CHAT_ROOM_CLOSED);
        ChatMessage message = ChatMessage.text(roomId, room.nextSeq(), memberId, content, key, Instant.now());
        repository.updateRoom(room);
        repository.insertMessage(message);
        return new SendMessageResult(ChatMessageResult.from(message, false), true);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResult> getMessages(
            UUID roomId, MemberId memberId, Long afterSeq, Long beforeSeq, int size) {
        if (afterSeq != null && beforeSeq != null) {
            throw new BusinessException(ChatErrorCode.CHAT_INVALID_MESSAGE_RANGE);
        }
        repository.findRoom(roomId).orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_ROOM_NOT_FOUND));
        ChatRoomMember member = getActiveMember(roomId, memberId);
        var messages = repository.findMessages(roomId, member.firstVisibleSeq(), afterSeq, beforeSeq, size);
        var hiddenIds = repository.findPersonallyHiddenMessageIds(
                messages.stream().map(ChatMessage::id).toList(), memberId);
        return messages.stream()
                .map(message -> ChatMessageResult.from(message, hiddenIds.contains(message.id())))
                .toList();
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
