package com.mogu.chat.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface JpaChatRoomRepository extends JpaRepository<ChatRoomJpaEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoomJpaEntity r where r.id = :roomId")
    Optional<ChatRoomJpaEntity> findLockedById(@Param("roomId") UUID roomId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoomJpaEntity r where r.groupId = :groupId")
    Optional<ChatRoomJpaEntity> findLockedByGroupId(@Param("groupId") UUID groupId);
}
