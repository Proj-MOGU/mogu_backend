package com.mogu.groupbuy.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gb_group_buy")
public class GroupBuyJpaEntity {
    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "type", nullable = false)
    private String type;

    @Column(name = "host_member_id", nullable = false)
    private UUID hostMemberId;

    @Column(name = "post_id", nullable = true)
    private UUID postId;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected GroupBuyJpaEntity() {}

    GroupBuyJpaEntity(
            UUID id, String type, UUID hostMemberId, UUID postId, String status, Instant createdAt, Long version) {
        this.id = id;
        this.type = type;
        this.hostMemberId = hostMemberId;
        this.postId = postId;
        this.status = status;
        this.createdAt = createdAt;
        this.version = version;
    }

    public UUID id() {
        return id;
    }

    public String type() {
        return type;
    }

    public UUID hostMemberId() {
        return hostMemberId;
    }

    public UUID postId() {
        return postId;
    }

    public String status() {
        return status;
    }

    public Long version() {
        return version;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
