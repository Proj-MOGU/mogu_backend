package com.mogu.auth.application;

import com.mogu.auth.domain.AuthAccountRepository;
import com.mogu.auth.domain.OperatorRepository;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import java.time.Clock;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperatorAuthorizer {
    private final OperatorRepository operators;
    private final AuthAccountRepository accounts;
    private final Clock clock;

    public OperatorAuthorizer(
            OperatorRepository operators, AuthAccountRepository accounts, @Qualifier("authClock") Clock clock) {
        this.operators = operators;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<OperatorId> findActiveOperator(MemberId memberId) {
        return operators
                .findActiveByMember(memberId)
                .filter(operator -> accounts.findByMemberId(memberId)
                        .filter(account -> !account.isWithdrawn() && !account.isSanctionedAt(clock.instant()))
                        .isPresent());
    }
}
