package com.mogu.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.mogu.auth.domain.*;
import com.mogu.common.auth.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OperatorAuthorizerTest {
    private final OperatorRepository operators = mock(OperatorRepository.class);
    private final AuthAccountRepository accounts = mock(AuthAccountRepository.class);
    private final Instant now = Instant.parse("2026-12-01T00:00:00Z");
    private final OperatorAuthorizer authorizer =
            new OperatorAuthorizer(operators, accounts, Clock.fixed(now, ZoneOffset.UTC));
    private final MemberId member = new MemberId(UUID.randomUUID());
    private final OperatorId operator = new OperatorId(UUID.randomUUID());

    @Test
    @DisplayName("계정 없는 운영 권한은 거부한다")
    void rejectsMissingAccount() {
        // given
        when(operators.findActiveByMember(member)).thenReturn(Optional.of(operator));
        when(accounts.findByMemberId(member)).thenReturn(Optional.empty());
        // when / then
        assertThat(authorizer.findActiveOperator(member)).isEmpty();
    }

    @Test
    @DisplayName("운영 권한이 없으면 계정을 조회하지 않는다")
    void rejectsMissingAssignment() {
        // given
        when(operators.findActiveByMember(member)).thenReturn(Optional.empty());
        // when / then
        assertThat(authorizer.findActiveOperator(member)).isEmpty();
        verifyNoInteractions(accounts);
    }

    @Test
    @DisplayName("권한 확인 결과를 캐시하지 않는다")
    void observesNextRepositoryResult() {
        // given
        var account = AuthAccount.register(
                member, new DiHash("a".repeat(64)), new SocialIdentity(AuthProvider.KAKAO, "owner"), now);
        when(operators.findActiveByMember(member)).thenReturn(Optional.of(operator), Optional.empty());
        when(accounts.findByMemberId(member)).thenReturn(Optional.of(account));
        // when / then
        assertThat(authorizer.findActiveOperator(member)).contains(operator);
        assertThat(authorizer.findActiveOperator(member)).isEmpty();
        verify(operators, times(2)).findActiveByMember(member);
    }
}
