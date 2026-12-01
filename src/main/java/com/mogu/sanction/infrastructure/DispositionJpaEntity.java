package com.mogu.sanction.infrastructure;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sanction_disposition")
@org.hibernate.annotations.Immutable
public class DispositionJpaEntity {
    @Id
    @Column(name = "id")
    UUID id;

    @Column(name = "member_id")
    UUID memberId;

    @Column(name = "type")
    String type;

    @Column(name = "duration_days")
    Integer durationDays;

    @Column(name = "starts_at")
    Instant startsAt;

    @Column(name = "ends_at")
    Instant endsAt;

    @Column(name = "reason_code")
    String reasonCode;

    @Column(name = "detail", length = 1000)
    String detail;

    @Column(name = "operator_id")
    UUID operatorId;

    @Column(name = "decided_at")
    Instant decidedAt;

    protected DispositionJpaEntity() {}
}
