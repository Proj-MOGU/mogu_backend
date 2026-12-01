package com.mogu.chat.application;

import com.mogu.chat.domain.ChatRepository;
import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomMember;
import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatRoomService {
    private final ChatRepository repository;

    public ChatRoomService(ChatRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void openRoom(UUID groupId) {
        repository.insertRoomIfAbsent(ChatRoom.open(groupId, Instant.now()));
    }

    @Transactional
    public void closeRoom(UUID groupId) {
        repository.findLockedRoomByGroupId(groupId).filter(ChatRoom::isOpen).ifPresent(room -> {
            room.close(Instant.now());
            repository.updateRoom(room);
        });
    }

    @Transactional
    public void addMember(UUID groupId, MemberId memberId) {
        repository.findLockedRoomByGroupId(groupId).filter(ChatRoom::isOpen).ifPresent(room -> {
            if (repository.findActiveMember(room.id(), memberId).isEmpty()) {
                repository.insertMember(ChatRoomMember.join(room, memberId, Instant.now()));
            }
        });
    }

    @Transactional
    public void removeMember(UUID groupId, MemberId memberId) {
        repository
                .findLockedRoomByGroupId(groupId)
                .ifPresent(room -> repository
                        .findActiveMember(room.id(), memberId)
                        .ifPresent(member -> repository.updateMember(member.leave(Instant.now()))));
    }
}
