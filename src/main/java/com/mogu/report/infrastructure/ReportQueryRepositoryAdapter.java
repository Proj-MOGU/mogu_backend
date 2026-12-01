package com.mogu.report.infrastructure;

import com.mogu.report.domain.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReportQueryRepositoryAdapter implements ReportQueryRepository {
    private final JdbcTemplate jdbc;

    public ReportQueryRepositoryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<PendingReport> findPending(long offset, int limit) {
        return jdbc.query(
                """
                SELECT r.id, r.target_type, r.target_id, r.reported_member_id, r.reporter_id,
                       r.reason_code, r.reported_at,
                       count(*) OVER (PARTITION BY r.reported_member_id) AS pending_count
                FROM report r
                WHERE NOT EXISTS (SELECT 1 FROM report_decision d WHERE d.report_id = r.id)
                ORDER BY pending_count DESC, r.reported_at ASC, r.id ASC
                LIMIT ? OFFSET ?
                """,
                (rs, row) -> new PendingReport(
                        rs.getObject("id", UUID.class),
                        ReportTargetType.valueOf(rs.getString("target_type")),
                        rs.getObject("target_id", UUID.class),
                        rs.getObject("reported_member_id", UUID.class),
                        rs.getObject("reporter_id", UUID.class),
                        ReasonCode.valueOf(rs.getString("reason_code")),
                        rs.getTimestamp("reported_at").toInstant(),
                        rs.getLong("pending_count")),
                limit,
                offset);
    }

    @Override
    public Optional<ReportDetail> findDetailById(UUID reportId) {
        return jdbc
                .query(
                        """
                SELECT r.*, d.result, d.disposition_id, d.operator_id, d.reason, d.decided_at
                FROM report r LEFT JOIN report_decision d ON d.report_id = r.id WHERE r.id = ?
                """,
                        (rs, row) -> {
                            String result = rs.getString("result");
                            ReportDecisionView decision = result == null
                                    ? null
                                    : new ReportDecisionView(
                                            ReportDecisionResult.valueOf(result),
                                            rs.getObject("disposition_id", UUID.class),
                                            rs.getObject("operator_id", UUID.class),
                                            rs.getString("reason"),
                                            rs.getTimestamp("decided_at").toInstant());
                            return new ReportDetail(
                                    rs.getObject("id", UUID.class),
                                    rs.getObject("reporter_id", UUID.class),
                                    ReportTargetType.valueOf(rs.getString("target_type")),
                                    rs.getObject("target_id", UUID.class),
                                    rs.getObject("reported_member_id", UUID.class),
                                    ReasonCode.valueOf(rs.getString("reason_code")),
                                    rs.getString("detail"),
                                    rs.getString("evidence_snapshot"),
                                    rs.getTimestamp("reported_at").toInstant(),
                                    result == null ? ReportStatus.PENDING : ReportStatus.valueOf(result),
                                    decision);
                        },
                        reportId)
                .stream()
                .findFirst();
    }
}
