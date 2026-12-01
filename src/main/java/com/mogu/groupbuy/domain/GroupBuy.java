package com.mogu.groupbuy.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class GroupBuy {
    private final GroupId id;
    private final GroupType type;
    private final MemberId hostId;
    private final PostId postId;
    private final GroupStatus status;
    private final Instant createdAt;
    private Long version;

    private GroupBuy(
            GroupId id,
            GroupType type,
            MemberId hostId,
            PostId postId,
            GroupStatus status,
            Instant createdAt,
            Long version) {
        this.id = Objects.requireNonNull(id);
        this.type = Objects.requireNonNull(type);
        this.hostId = Objects.requireNonNull(hostId);
        if ((type == GroupType.SUBSCRIPTION) != (postId == null)) {
            throw new IllegalArgumentException("Post reference must match group type");
        }
        this.postId = postId;
        this.status = Objects.requireNonNull(status);
        this.createdAt = Objects.requireNonNull(createdAt).truncatedTo(ChronoUnit.MICROS);
        this.version = version;
    }

    public static GroupBuy createForPost(
            GroupId id, GroupType type, MemberId hostId, PostId postId, Instant createdAt) {
        if (type == GroupType.SUBSCRIPTION) {
            throw new IllegalArgumentException("Subscription groups cannot be created for a post");
        }
        return new GroupBuy(id, type, hostId, postId, GroupStatus.ACTIVE, createdAt, null);
    }

    public static GroupBuy reconstitute(
            GroupId id,
            GroupType type,
            MemberId hostId,
            PostId postId,
            GroupStatus status,
            Instant createdAt,
            Long version) {
        return new GroupBuy(id, type, hostId, postId, status, createdAt, version);
    }

    public GroupId id() {
        return id;
    }

    public GroupType type() {
        return type;
    }

    public MemberId hostId() {
        return hostId;
    }

    public PostId postId() {
        return postId;
    }

    public GroupStatus status() {
        return status;
    }

    public Long version() {
        return version;
    }

    /** Called by the repository after a successful flush. */
    public void markPersisted(Long version) {
        this.version = Objects.requireNonNull(version);
    }

    public Instant createdAt() {
        return createdAt;
    }
}
