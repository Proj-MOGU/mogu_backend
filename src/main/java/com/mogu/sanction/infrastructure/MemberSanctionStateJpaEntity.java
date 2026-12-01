package com.mogu.sanction.infrastructure;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sanction_member_state")
public class MemberSanctionStateJpaEntity {
    @Id
    @Column(name = "member_id")
    UUID memberId;

    @Column(name = "login_blocked_until")
    Instant loginBlockedUntil;

    @Column(name = "permanently_banned")
    boolean permanentlyBanned;

    @Column(name = "updated_at")
    Instant updatedAt;

    protected MemberSanctionStateJpaEntity() {}
}
