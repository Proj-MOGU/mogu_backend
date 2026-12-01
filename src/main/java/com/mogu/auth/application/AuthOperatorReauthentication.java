package com.mogu.auth.application;

import com.mogu.auth.domain.AuthAccountRepository;
import com.mogu.auth.domain.AuthErrorCode;
import com.mogu.auth.domain.AuthProvider;
import com.mogu.auth.domain.OperatorRepository;
import com.mogu.auth.domain.SocialIdentity;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.auth.OperatorReauthentication;
import com.mogu.common.error.BusinessException;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthOperatorReauthentication implements OperatorReauthentication {
    private final OperatorRepository operators;
    private final AuthAccountRepository accounts;
    private final SocialTokenVerificationService verification;
    private final Clock clock;

    public AuthOperatorReauthentication(
            OperatorRepository operators,
            AuthAccountRepository accounts,
            SocialTokenVerificationService verification,
            @Qualifier("authClock") Clock clock) {
        this.operators = operators;
        this.accounts = accounts;
        this.verification = verification;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void confirm(OperatorId operatorId, String provider, String idToken) {
        var member = operators
                .findActiveMemberByOperator(operatorId)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.OPERATOR_REQUIRED));
        var account = accounts.findByMemberId(member)
                .filter(a -> !a.isWithdrawn() && !a.isSanctionedAt(clock.instant()))
                .orElseThrow(() -> new BusinessException(AuthErrorCode.OPERATOR_REQUIRED));
        try {
            var verified = verification.verifyToken(AuthProvider.from(provider), idToken);
            var identity = new SocialIdentity(verified.provider(), verified.subject());
            if (account.socialIdentities().stream()
                    .noneMatch(linked -> linked.identity().equals(identity)))
                throw new BusinessException(AuthErrorCode.REAUTHENTICATION_FAILED);
            verification.consumeNonce(verified);
        } catch (BusinessException exception) {
            if (exception.errorCode() == AuthErrorCode.INVALID_SOCIAL_TOKEN)
                throw new BusinessException(AuthErrorCode.REAUTHENTICATION_FAILED);
            throw exception;
        }
    }
}
