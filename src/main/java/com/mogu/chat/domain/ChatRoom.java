package com.mogu.chat.domain;

import com.mogu.common.groupbuy.GroupId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public final class ChatRoom {
    private final UUID id;
    private final GroupId groupId;
    private ChatRoomStatus status;
    private long lastSeq;
    private final Instant createdAt;
    private Instant closedAt;

    private ChatRoom(
            UUID id, GroupId groupId, ChatRoomStatus status, long lastSeq, Instant createdAt, Instant closedAt) {
        this.id = id;
        this.groupId = groupId;
        this.status = status;
        this.lastSeq = lastSeq;
        this.createdAt = createdAt;
        this.closedAt = closedAt;
    }

    public static ChatRoom open(GroupId groupId, Instant now) {
        return new ChatRoom(
                UUID.randomUUID(), groupId, ChatRoomStatus.OPEN, 0, now.truncatedTo(ChronoUnit.MICROS), null);
    }

    public static ChatRoom reconstitute(
            UUID id, GroupId groupId, ChatRoomStatus status, long lastSeq, Instant createdAt, Instant closedAt) {
        return new ChatRoom(id, groupId, status, lastSeq, createdAt, closedAt);
    }

    public boolean isOpen() {
        return status == ChatRoomStatus.OPEN;
    }

    public void close(Instant now) {
        if (isOpen()) {
            status = ChatRoomStatus.CLOSED;
            closedAt = now.truncatedTo(ChronoUnit.MICROS);
        }
    }

    public long nextSeq() {
        if (!isOpen()) throw new IllegalStateException("Closed room cannot allocate a sequence");
        lastSeq = Math.incrementExact(lastSeq);
        return lastSeq;
    }

    public UUID id() {
        return id;
    }

    public GroupId groupId() {
        return groupId;
    }

    public ChatRoomStatus status() {
        return status;
    }

    public long lastSeq() {
        return lastSeq;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant closedAt() {
        return closedAt;
    }
}
