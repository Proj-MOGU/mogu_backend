package com.mogu.sanction.infrastructure;

import com.mogu.report.domain.ReasonCode;
import com.mogu.sanction.domain.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DispositionHistoryRepositoryAdapter implements DispositionHistoryRepository {
    private final JdbcTemplate jdbc;

    public DispositionHistoryRepositoryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DispositionHistory> findByMemberId(UUID memberId) {
        return jdbc.query(
                """
                SELECT d.*, l.id AS lift_id, l.operator_id AS lift_operator_id, l.reason AS lift_reason, l.lifted_at,
                       ARRAY(SELECT dr.report_id FROM sanction_disposition_report dr
                             WHERE dr.disposition_id = d.id ORDER BY dr.report_id) AS report_ids
                FROM sanction_disposition d LEFT JOIN sanction_lift l ON l.disposition_id = d.id
                WHERE d.member_id = ? ORDER BY d.decided_at DESC, d.id ASC
                """,
                (rs, row) -> {
                    UUID liftId = rs.getObject("lift_id", UUID.class);
                    LiftHistory lift = liftId == null
                            ? null
                            : new LiftHistory(
                                    liftId,
                                    rs.getObject("lift_operator_id", UUID.class),
                                    rs.getString("lift_reason"),
                                    rs.getTimestamp("lifted_at").toInstant());
                    var array = rs.getArray("report_ids");
                    List<UUID> reportIds;
                    try {
                        reportIds = List.of((UUID[]) array.getArray());
                    } finally {
                        array.free();
                    }
                    var endsAt = rs.getTimestamp("ends_at");
                    return new DispositionHistory(
                            rs.getObject("id", UUID.class),
                            DispositionType.valueOf(rs.getString("type")),
                            rs.getObject("duration_days", Integer.class),
                            rs.getTimestamp("starts_at").toInstant(),
                            endsAt == null ? null : endsAt.toInstant(),
                            ReasonCode.valueOf(rs.getString("reason_code")),
                            rs.getString("detail"),
                            rs.getObject("operator_id", UUID.class),
                            rs.getTimestamp("decided_at").toInstant(),
                            reportIds,
                            lift);
                },
                memberId);
    }
}
