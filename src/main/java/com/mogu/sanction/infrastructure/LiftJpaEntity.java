package com.mogu.sanction.infrastructure;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sanction_lift")
@org.hibernate.annotations.Immutable
public class LiftJpaEntity {
    @Id
    @Column(name = "id")
    UUID id;

    @Column(name = "disposition_id")
    UUID dispositionId;

    @Column(name = "operator_id")
    UUID operatorId;

    @Column(name = "reason", length = 1000)
    String reason;

    @Column(name = "lifted_at")
    Instant liftedAt;

    protected LiftJpaEntity() {}
}
