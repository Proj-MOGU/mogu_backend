package com.mogu.chat.infrastructure;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageReport;
import com.mogu.chat.domain.ChatMessageReportStatus;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRepositoryAdapter implements ChatRepository {
    private final JpaChatRoomRepository rooms;
    private final EntityManager entityManager;
    private final ChatMapper mapper = new ChatMapper();

    public ChatRepositoryAdapter(JpaChatRoomRepository rooms, EntityManager entityManager) {
        this.rooms = rooms;
        this.entityManager = entityManager;
    }

    @Override
    public void insertRoomIfAbsent(ChatRoom room) {
        entityManager
                .createNativeQuery("""
                    insert into chat_room (id, group_id, status, last_seq, created_at, closed_at)
                    values (:id, :groupId, :status, :lastSeq, :createdAt, null)
                    on conflict (group_id) do nothing
                    """)
                .setParameter("id", room.id())
                .setParameter("groupId", room.groupId().value())
                .setParameter("status", room.status().name())
                .setParameter("lastSeq", room.lastSeq())
                .setParameter("createdAt", room.createdAt())
                .executeUpdate();
    }

    @Override
    public Optional<ChatRoom> findRoom(UUID roomId) {
        return rooms.findById(roomId).map(mapper::toDomain);
    }

    @Override
    public Optional<ChatRoom> findLockedRoom(UUID roomId) {
        // A listener can invoke multiple use cases in one transaction. Preserve pending changes before refreshing.
        entityManager.flush();
        return rooms.findLockedById(roomId).map(this::refreshLockedRoom);
    }

    @Override
    public Optional<ChatRoom> findLockedRoomByGroupId(GroupId groupId) {
        entityManager.flush();
        return rooms.findLockedByGroupId(groupId.value()).map(this::refreshLockedRoom);
    }

    private ChatRoom refreshLockedRoom(ChatRoomJpaEntity entity) {
        // TS-0003: a lock query can return an already managed, stale instance.
        entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return mapper.toDomain(entity);
    }

    @Override
    public void updateRoom(ChatRoom room) {
        mapper.update(room, entityManager.find(ChatRoomJpaEntity.class, room.id()));
    }

    @Override
    public Optional<ChatRoomMember> findActiveMember(UUID roomId, MemberId memberId) {
        return entityManager
                .createQuery("""
                    select m from ChatRoomMemberJpaEntity m
                    where m.roomId = :roomId and m.memberId = :memberId and m.leftAt is null
                    """, ChatRoomMemberJpaEntity.class)
                .setParameter("roomId", roomId)
                .setParameter("memberId", memberId.value())
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst()
                .map(mapper::toDomain);
    }

    @Override
    public void insertMember(ChatRoomMember member) {
        entityManager.persist(mapper.toJpaEntity(member));
    }

    @Override
    public void updateMember(ChatRoomMember member) {
        entityManager.find(ChatRoomMemberJpaEntity.class, member.id()).leftAt = member.leftAt();
    }

    @Override
    public List<ChatRoom> findActiveRooms(MemberId memberId) {
        return entityManager
                .createQuery("""
                    select r from ChatRoomJpaEntity r where exists (
                        select m.id from ChatRoomMemberJpaEntity m
                        where m.roomId = r.id and m.memberId = :memberId and m.leftAt is null
                    ) order by r.createdAt, r.id
                    """, ChatRoomJpaEntity.class)
                .setParameter("memberId", memberId.value())
                .getResultList()
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public Optional<ChatMessage> findMessage(UUID roomId, MemberId senderId, UUID key) {
        return entityManager
                .createQuery("""
                    select m from ChatMessageJpaEntity m
                    where m.roomId = :roomId and m.senderId = :senderId and m.clientMessageKey = :key
                    """, ChatMessageJpaEntity.class)
                .setParameter("roomId", roomId)
                .setParameter("senderId", senderId.value())
                .setParameter("key", key)
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst()
                .map(mapper::toDomain);
    }

    @Override
    public void insertMessage(ChatMessage message) {
        entityManager.persist(mapper.toJpaEntity(message));
    }

    @Override
    public List<ChatMessage> findMessages(UUID roomId, long firstVisibleSeq, Long afterSeq, Long beforeSeq, int size) {
        String range = afterSeq != null ? " and m.seq > :cursor" : beforeSeq != null ? " and m.seq < :cursor" : "";
        String order = afterSeq != null ? " asc" : " desc";
        var query = entityManager
                .createQuery(
                        "select m from ChatMessageJpaEntity m where m.roomId = :roomId and m.seq > :visible" + range
                                + " order by m.seq" + order,
                        ChatMessageJpaEntity.class)
                .setParameter("roomId", roomId)
                .setParameter("visible", firstVisibleSeq)
                .setMaxResults(size);
        if (afterSeq != null || beforeSeq != null)
            query.setParameter("cursor", afterSeq != null ? afterSeq : beforeSeq);
        var result = new ArrayList<>(
                query.getResultList().stream().map(mapper::toDomain).toList());
        if (afterSeq == null) Collections.reverse(result);
        return List.copyOf(result);
    }

    @Override
    public Optional<ChatMessage> findMessage(UUID messageId) {
        return Optional.ofNullable(entityManager.find(ChatMessageJpaEntity.class, messageId))
                .map(mapper::toDomain);
    }

    @Override
    public Optional<ChatMessage> findLockedMessage(UUID messageId) {
        // Preserve pending changes when multiple events arrive in the publisher's transaction.
        entityManager.flush();
        return entityManager
                .createQuery("select m from ChatMessageJpaEntity m where m.id = :id", ChatMessageJpaEntity.class)
                .setParameter("id", messageId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList()
                .stream()
                .findFirst()
                .map(entity -> {
                    // TS-0003: lock acquisition alone does not reload a managed instance.
                    entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
                    return mapper.toDomain(entity);
                });
    }

    @Override
    public void updateMessageHiddenForAll(UUID messageId, boolean hiddenForAll) {
        entityManager.find(ChatMessageJpaEntity.class, messageId).hiddenForAll = hiddenForAll;
    }

    @Override
    public Optional<ChatMessageReport> findReport(UUID reportId) {
        return entityManager
                .createQuery(
                        "select r from ChatMessageReportJpaEntity r where r.reportId = :id",
                        ChatMessageReportJpaEntity.class)
                .setParameter("id", reportId)
                .getResultList()
                .stream()
                .findFirst()
                .map(entity -> {
                    // The caller may have read reports before another transaction obtained the message lock.
                    entityManager.refresh(entity);
                    return mapper.toDomain(entity);
                });
    }

    @Override
    public void insertReport(ChatMessageReport report) {
        entityManager.persist(mapper.toJpaEntity(report));
    }

    @Override
    public void updateReport(ChatMessageReport report) {
        var entity = entityManager.find(ChatMessageReportJpaEntity.class, report.id());
        entity.status = report.status();
        entity.updatedAt = report.updatedAt();
    }

    @Override
    public List<ChatMessageReport> findReports(UUID messageId) {
        return entityManager
                .createQuery(
                        "select r from ChatMessageReportJpaEntity r where r.messageId = :id",
                        ChatMessageReportJpaEntity.class)
                .setParameter("id", messageId)
                .getResultList()
                .stream()
                .map(entity -> {
                    entityManager.refresh(entity);
                    return mapper.toDomain(entity);
                })
                .toList();
    }

    @Override
    public Set<UUID> findPersonallyHiddenMessageIds(List<UUID> messageIds, MemberId memberId) {
        if (messageIds.isEmpty()) return Set.of();
        return new HashSet<>(entityManager
                .createQuery("""
                    select distinct r.messageId from ChatMessageReportJpaEntity r
                    where r.messageId in :ids and r.reporterId = :memberId and r.status in :statuses
                    """, UUID.class)
                .setParameter("ids", messageIds)
                .setParameter("memberId", memberId.value())
                .setParameter("statuses", List.of(ChatMessageReportStatus.REPORTED, ChatMessageReportStatus.UPHELD))
                .getResultList());
    }
}
