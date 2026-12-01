package com.mogu.auth.infrastructure;

import com.mogu.auth.domain.OperatorRepository;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOperatorRepository implements OperatorRepository {
    private final JdbcClient jdbc;

    public JdbcOperatorRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isAssignedTo(OperatorId operatorId, MemberId memberId) {
        Objects.requireNonNull(operatorId, "operatorId is required");
        Objects.requireNonNull(memberId, "memberId is required");
        return jdbc.sql("SELECT EXISTS(SELECT 1 FROM auth_operator WHERE operator_id = :operator AND member_id"
                        + " = :member)")
                .param("operator", operatorId.value())
                .param("member", memberId.value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<OperatorId> findActiveByMember(MemberId memberId) {
        Objects.requireNonNull(memberId, "memberId is required");
        return jdbc.sql("SELECT operator_id FROM auth_operator WHERE member_id = :member AND revoked_at IS" + " NULL")
                .param("member", memberId.value())
                .query(UUID.class)
                .optional()
                .map(OperatorId::new);
    }

    @Override
    public Optional<MemberId> findActiveMemberByOperator(OperatorId operatorId) {
        Objects.requireNonNull(operatorId, "operatorId is required");
        return jdbc.sql("SELECT member_id FROM auth_operator WHERE operator_id = :operator AND revoked_at IS NULL")
                .param("operator", operatorId.value())
                .query(UUID.class)
                .optional()
                .map(MemberId::new);
    }
}
