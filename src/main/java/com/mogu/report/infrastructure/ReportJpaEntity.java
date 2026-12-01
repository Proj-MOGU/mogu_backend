package com.mogu.report.infrastructure;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report")
@org.hibernate.annotations.Immutable
public class ReportJpaEntity {
    @Id
    @Column(name = "id")
    UUID id;

    @Column(name = "reporter_id")
    UUID reporterId;

    @Column(name = "target_type")
    String targetType;

    @Column(name = "target_id")
    UUID targetId;

    @Column(name = "reported_member_id")
    UUID reportedMemberId;

    @Column(name = "reason_code")
    String reasonCode;

    @Column(name = "detail", length = 1000)
    String detail;

    @Column(name = "evidence_snapshot", columnDefinition = "text")
    String evidenceSnapshot;

    @Column(name = "reported_at")
    Instant reportedAt;

    protected ReportJpaEntity() {}
}
