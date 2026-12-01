package com.mogu.report.infrastructure;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report_decision")
@org.hibernate.annotations.Immutable
public class ReportDecisionJpaEntity {
    @Id
    @Column(name = "id")
    UUID id;

    @Column(name = "report_id")
    UUID reportId;

    @Column(name = "result")
    String result;

    @Column(name = "disposition_id")
    UUID dispositionId;

    @Column(name = "operator_id")
    UUID operatorId;

    @Column(name = "reason", length = 1000)
    String reason;

    @Column(name = "decided_at")
    Instant decidedAt;

    protected ReportDecisionJpaEntity() {}
}
