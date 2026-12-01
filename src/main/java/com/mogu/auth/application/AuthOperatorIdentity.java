package com.mogu.auth.application;

import com.mogu.auth.domain.OperatorRepository;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.auth.OperatorIdentity;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AuthOperatorIdentity implements OperatorIdentity {
    private final OperatorRepository operators;

    public AuthOperatorIdentity(OperatorRepository operators) {
        this.operators = operators;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSameMember(OperatorId operatorId, MemberId memberId) {
        Objects.requireNonNull(operatorId, "operatorId is required");
        Objects.requireNonNull(memberId, "memberId is required");
        return operators.isAssignedTo(operatorId, memberId);
    }
}
