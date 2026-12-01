package com.mogu.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.mogu.auth.domain.*;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.error.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AuthOperatorReauthenticationTest {
    private final OperatorRepository operators = mock(OperatorRepository.class);
    private final AuthAccountRepository accounts = mock(AuthAccountRepository.class);
    private final SocialTokenVerificationService verification = mock(SocialTokenVerificationService.class);
    private final Instant now = Instant.parse("2026-12-01T00:00:00Z");
    private final AuthOperatorReauthentication reauthentication =
            new AuthOperatorReauthentication(operators, accounts, verification, Clock.fixed(now, ZoneOffset.UTC));
    private final MemberId member = new MemberId(UUID.randomUUID());
    private final OperatorId operator = new OperatorId(UUID.randomUUID());

    private void activeAccount() {
        when(operators.findActiveMemberByOperator(operator)).thenReturn(Optional.of(member));
        when(accounts.findByMemberId(member))
                .thenReturn(Optional.of(AuthAccount.register(
                        member, new DiHash("a".repeat(64)), new SocialIdentity(AuthProvider.KAKAO, "owner"), now)));
    }

    @Test
    @DisplayName("소셜 제공자 장애는 503 계약을 유지하며 nonce를 소모하지 않는다")
    void preservesProviderUnavailable() {
        // given
        activeAccount();
        when(verification.verifyToken(AuthProvider.KAKAO, "token"))
                .thenThrow(new BusinessException(AuthErrorCode.PROVIDER_UNAVAILABLE));
        // when / then
        assertError(AuthErrorCode.PROVIDER_UNAVAILABLE);
        verify(verification, never()).consumeNonce(any());
    }

    @Test
    @DisplayName("서명 검증 실패는 재인증 실패로 변환한다")
    void translatesInvalidToken() {
        // given
        activeAccount();
        when(verification.verifyToken(AuthProvider.KAKAO, "token"))
                .thenThrow(new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN));
        // when / then
        assertError(AuthErrorCode.REAUTHENTICATION_FAILED);
        verify(verification, never()).consumeNonce(any());
    }

    @Test
    @DisplayName("nonce 재사용 오류는 재인증 실패로 변환한다")
    void translatesNonceReplay() {
        // given
        activeAccount();
        var identity = new VerifiedSocialIdentity(AuthProvider.KAKAO, "owner", "nonce");
        when(verification.verifyToken(AuthProvider.KAKAO, "token")).thenReturn(identity);
        doThrow(new BusinessException(AuthErrorCode.INVALID_SOCIAL_TOKEN))
                .when(verification)
                .consumeNonce(identity);
        // when / then
        assertError(AuthErrorCode.REAUTHENTICATION_FAILED);
    }

    @Test
    @DisplayName("다른 소셜 계정이면 nonce 소모 전에 중단한다")
    void checksOwnershipBeforeNonce() {
        // given
        activeAccount();
        when(verification.verifyToken(AuthProvider.KAKAO, "token"))
                .thenReturn(new VerifiedSocialIdentity(AuthProvider.KAKAO, "other", "nonce"));
        // when / then
        assertError(AuthErrorCode.REAUTHENTICATION_FAILED);
        verify(verification, never()).consumeNonce(any());
    }

    @Test
    @DisplayName("운영자 계정이 없으면 소셜 검증을 호출하지 않는다")
    void rejectsMissingAccount() {
        // given
        when(operators.findActiveMemberByOperator(operator)).thenReturn(Optional.of(member));
        when(accounts.findByMemberId(member)).thenReturn(Optional.empty());
        // when / then
        assertError(AuthErrorCode.OPERATOR_REQUIRED);
        verifyNoInteractions(verification);
    }

    private void assertError(AuthErrorCode code) {
        assertThatThrownBy(() -> reauthentication.confirm(operator, "kakao", "token"))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
