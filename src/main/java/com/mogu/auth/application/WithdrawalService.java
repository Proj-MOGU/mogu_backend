package com.mogu.auth.application;

import com.mogu.auth.domain.AuthErrorCode;
import com.mogu.auth.domain.AuthProvider;
import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
public class WithdrawalService {
    private static final Logger log = LoggerFactory.getLogger(WithdrawalService.class);
    private final WithdrawalAccountQuery accounts;
    private final SocialTokenVerificationService verification;
    private final WithdrawalCompletionService completion;

    public WithdrawalService(
            WithdrawalAccountQuery accounts,
            SocialTokenVerificationService verification,
            WithdrawalCompletionService completion) {
        this.accounts = accounts;
        this.verification = verification;
        this.completion = completion;
    }

    public void withdraw(MemberId memberId, AuthProvider provider, String idToken) {
        if (accounts.isWithdrawn(memberId)) return;
        try {
            var verified = verification.verifyToken(provider, idToken);
            withdrawWithRetry(memberId, verified);
        } catch (BusinessException exception) {
            var failure = exception.errorCode() == AuthErrorCode.INVALID_SOCIAL_TOKEN
                    ? new BusinessException(AuthErrorCode.REAUTHENTICATION_FAILED)
                    : exception;
            if (failure.errorCode() == AuthErrorCode.REAUTHENTICATION_FAILED) {
                // 동시에 들어온 같은 요청이 먼저 탈퇴를 끝낸 경우 멱등하게 204
                if (accounts.isWithdrawn(memberId)) return;
            }
            throw failure;
        }
    }

    private void withdrawWithRetry(MemberId memberId, VerifiedSocialIdentity verified) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                // 프록시 밖에서 호출해야 커밋 실패도 잡고 다음 시도를 새 트랜잭션으로 시작한다.
                completion.withdraw(memberId, verified);
                return;
            } catch (PessimisticLockingFailureException exception) {
                log.warn(
                        "Withdrawal lock failure memberId={} exception={} attempt={}",
                        memberId.value(),
                        exception.getClass().getSimpleName(),
                        attempt);
                if (attempt == 2) throw new BusinessException(AuthErrorCode.RETRY_LATER);
            }
        }
    }
}
