package com.mogu.auth;

import static org.assertj.core.api.Assertions.*;

import com.mogu.auth.application.NonceService;
import com.mogu.auth.domain.*;
import com.mogu.auth.support.LoginIntegrationSupport;
import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class OperatorReauthenticationIntegrationTest extends LoginIntegrationSupport {
    private final OperatorReauthentication reauthentication;
    private final TransactionTemplate transactions;

    @Autowired
    OperatorReauthenticationIntegrationTest(
            MockMvc mvc,
            JdbcClient jdbc,
            NonceService nonces,
            @Qualifier("authClock") Clock clock,
            JsonMapper json,
            OperatorReauthentication reauthentication,
            TransactionTemplate transactions) {
        super(mvc, jdbc, nonces, clock, json);
        this.reauthentication = reauthentication;
        this.transactions = transactions;
    }

    @Test
    @DisplayName("본인 소셜 재인증은 nonce를 한 번 소모하고 같은 토큰의 재사용은 거절한다")
    void confirmsOwnerAndRejectsReplay() throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        var operator = grant(account(subject, AccountStatus.ACTIVE, null));
        var idToken = token(subject);
        var before = usedNonces();
        // when
        confirm(operator, "kakao", idToken);
        // then
        assertThat(usedNonces()).isEqualTo(before + 1);
        assertError(() -> confirm(operator, "kakao", idToken), AuthErrorCode.REAUTHENTICATION_FAILED);
        assertThat(usedNonces()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("다른 회원 토큰은 거절하고 nonce를 소모하지 않아 본인 운영자가 다시 쓸 수 있다")
    void rejectsOtherIdentityWithoutConsumingNonce() throws Exception {
        // given
        var ownerSubject = UUID.randomUUID().toString();
        var otherSubject = UUID.randomUUID().toString();
        var owner = grant(account(ownerSubject, AccountStatus.ACTIVE, null));
        var other = grant(account(otherSubject, AccountStatus.ACTIVE, null));
        var idToken = token(otherSubject);
        var before = usedNonces();
        // when / then
        assertError(() -> confirm(owner, "kakao", idToken), AuthErrorCode.REAUTHENTICATION_FAILED);
        assertThat(usedNonces()).isEqualTo(before);
        confirm(other, "kakao", idToken);
        assertThat(usedNonces()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("호출 트랜잭션을 롤백하면 같은 토큰으로 다시 재인증할 수 있다")
    void rollsBackNonceWithCaller() throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        var operator = grant(account(subject, AccountStatus.ACTIVE, null));
        var idToken = token(subject);
        var before = usedNonces();
        // when
        transactions.executeWithoutResult(status -> {
            reauthentication.confirm(operator, "kakao", idToken);
            status.setRollbackOnly();
        });
        // then
        assertThat(usedNonces()).isEqualTo(before);
        confirm(operator, "kakao", idToken);
        assertThat(usedNonces()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("트랜잭션 밖에서는 재인증을 호출할 수 없다")
    void requiresCallerTransaction() {
        // given / when / then
        assertThatThrownBy(() -> reauthentication.confirm(new OperatorId(UUID.randomUUID()), "kakao", "unused"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"revoked", "withdrawn", "sanctioned", "unknown"})
    @DisplayName("회수 탈퇴 제재 또는 없는 운영자는 동일한 운영 권한 오류로 거절한다")
    void rejectsInactiveOperator(String state) throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        var member = account(subject, AccountStatus.ACTIVE, null);
        var operator = grant(member);
        if (state.equals("revoked"))
            jdbc.sql("UPDATE auth_operator SET revoked_at = now() WHERE member_id = :member")
                    .param("member", member.value())
                    .update();
        if (state.equals("withdrawn"))
            jdbc.sql("UPDATE auth_account SET status = 'WITHDRAWN', withdrawn_at = now() WHERE member_id = :member")
                    .param("member", member.value())
                    .update();
        if (state.equals("sanctioned"))
            jdbc.sql("UPDATE auth_account SET status = 'SANCTIONED' WHERE member_id = :member")
                    .param("member", member.value())
                    .update();
        var target = state.equals("unknown") ? new OperatorId(UUID.randomUUID()) : operator;
        var idToken = token(subject);
        var before = usedNonces();
        // when / then
        assertError(() -> confirm(target, "kakao", idToken), AuthErrorCode.OPERATOR_REQUIRED);
        assertThat(usedNonces()).isEqualTo(before);
    }

    @Test
    @DisplayName("지원하지 않는 제공자와 잘못된 토큰의 오류를 계약대로 반환한다")
    void handlesUnsupportedProviderAndInvalidToken() {
        // given
        var operator = grant(account(UUID.randomUUID().toString(), AccountStatus.ACTIVE, null));
        var before = usedNonces();
        // when / then
        assertError(() -> confirm(operator, "unsupported", "unused"), AuthErrorCode.UNSUPPORTED_PROVIDER);
        assertError(() -> confirm(operator, "kakao", "invalid"), AuthErrorCode.REAUTHENTICATION_FAILED);
        assertThat(usedNonces()).isEqualTo(before);
    }

    private void confirm(OperatorId operator, String provider, String token) {
        transactions.executeWithoutResult(status -> reauthentication.confirm(operator, provider, token));
    }

    private void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, AuthErrorCode code) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }

    private long usedNonces() {
        return jdbc.sql("SELECT count(*) FROM auth_used_nonce")
                .query(Long.class)
                .single();
    }

    private OperatorId grant(MemberId member) {
        var operator = new OperatorId(UUID.randomUUID());
        jdbc.sql("INSERT INTO auth_operator(operator_id, member_id, granted_at) VALUES (:operator, :member, now())")
                .param("operator", operator.value())
                .param("member", member.value())
                .update();
        return operator;
    }
}
