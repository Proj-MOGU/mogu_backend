package com.mogu.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.auth.application.NonceService;
import com.mogu.auth.domain.AccountStatus;
import com.mogu.auth.domain.OperatorRepository;
import com.mogu.auth.support.LoginIntegrationSupport;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.auth.OperatorIdentity;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Transactional
class OperatorIdentityIntegrationTest extends LoginIntegrationSupport {
    private static final String GRANT_SQL =
            "INSERT INTO auth_operator (operator_id, member_id, granted_at) VALUES (gen_random_uuid(),"
                    + " '<회원 UUID>', now()) ON CONFLICT (member_id) DO UPDATE SET revoked_at = NULL,"
                    + " granted_at = now();";
    private static final String REVOKE_SQL =
            "UPDATE auth_operator SET revoked_at = now() WHERE member_id = '<회원 UUID>' AND revoked_at IS" + " NULL;";

    private final OperatorIdentity identity;
    private final OperatorRepository operators;

    @Autowired
    OperatorIdentityIntegrationTest(
            MockMvc mvc,
            JdbcClient jdbc,
            NonceService nonces,
            @Qualifier("authClock") Clock clock,
            JsonMapper json,
            OperatorIdentity identity,
            OperatorRepository operators) {
        super(mvc, jdbc, nonces, clock, json);
        this.identity = identity;
        this.operators = operators;
    }

    @Test
    @DisplayName("운영자가 없는 앱 컨텍스트에서도 같은 사람 확인 빈을 주입받고 false를 반환한다")
    void startsAndResolvesIdentityWithoutOperators() {
        // given
        var member = account("empty-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        assertThat(jdbc.sql("SELECT count(*) FROM auth_operator")
                        .query(Long.class)
                        .single())
                .isZero();
        // when
        var same = identity.isSameMember(new OperatorId(UUID.randomUUID()), member);
        // then
        assertThat(same).isFalse();
        assertThat(operators.findActiveByMember(member)).isEmpty();
    }

    @Test
    @DisplayName("운영자 ID는 회원 ID와 다르며 부여받은 회원만 같은 사람이다")
    void matchesOnlyAssignedMember() {
        // given
        var memberA = account("a-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        var memberB = account("b-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        grant(memberA);
        // when
        var operator = operators.findActiveByMember(memberA).orElseThrow();
        // then
        assertThat(operator.value()).isNotEqualTo(memberA.value());
        assertThat(identity.isSameMember(operator, memberA)).isTrue();
        assertThat(identity.isSameMember(operator, memberB)).isFalse();
        assertThat(identity.isSameMember(new OperatorId(UUID.randomUUID()), memberA))
                .isFalse();
        assertThat(operators.findActiveByMember(memberB)).isEmpty();
    }

    @Test
    @DisplayName("회수 뒤에도 같은 사람이며 README SQL로 재부여하면 같은 운영자 ID가 활성화된다")
    void retainsIdentityAcrossRevocationAndRegrantUsingReadmeSql() {
        // given
        var member = account("regrant-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        grant(member);
        var operator = operators.findActiveByMember(member).orElseThrow();
        jdbc.sql("UPDATE auth_operator SET granted_at = now() - interval '1 day' WHERE member_id =" + " :member")
                .param("member", member.value())
                .update();
        // when
        jdbc.sql(REVOKE_SQL.replace("<회원 UUID>", member.toString())).update();
        // then
        assertThat(identity.isSameMember(operator, member)).isTrue();
        assertThat(operators.findActiveByMember(member)).isEmpty();
        // when
        grant(member);
        // then
        assertThat(operators.findActiveByMember(member)).contains(operator);
        assertThat(identity.isSameMember(operator, member)).isTrue();
        assertThat(jdbc.sql("SELECT granted_at = now() AND revoked_at IS NULL FROM auth_operator WHERE"
                                + " member_id = :member")
                        .param("member", member.value())
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    @DisplayName("같은 회원에 두 번째 운영자 행을 추가하면 UNIQUE 제약을 위반한다")
    void rejectsSecondOperatorForSameMember() {
        // given
        var member = account("unique-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        grant(member);
        // when / then
        assertThatThrownBy(() -> jdbc.sql(
                                "INSERT INTO auth_operator (operator_id, member_id, granted_at) VALUES (:operator,"
                                        + " :member, now())")
                        .param("operator", UUID.randomUUID())
                        .param("member", member.value())
                        .update())
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("탈퇴 회원도 같은 사람이며 활성 운영자 조회는 계정 상태를 확인하지 않는다")
    void matchesWithdrawnMemberAndFindsActiveOperatorRegardlessOfAccountStatus() {
        // given
        var member = account("withdrawn-" + UUID.randomUUID(), AccountStatus.ACTIVE, null);
        grant(member);
        var operator = operators.findActiveByMember(member).orElseThrow();
        // when
        jdbc.sql("UPDATE auth_account SET status = 'WITHDRAWN', withdrawn_at = now(), di_hash = NULL"
                        + " WHERE member_id = :member")
                .param("member", member.value())
                .update();
        // then
        assertThat(identity.isSameMember(operator, member)).isTrue();
        assertThat(operators.findActiveByMember(member)).contains(operator);
    }

    @Test
    @DisplayName("같은 사람 확인과 저장소는 null 인자를 거부한다")
    void rejectsNullArguments() {
        // given
        var operator = new OperatorId(UUID.randomUUID());
        var member = new MemberId(UUID.randomUUID());
        // when / then
        assertThatThrownBy(() -> identity.isSameMember(null, member)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> identity.isSameMember(operator, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> identity.isSameMember(null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> operators.isAssignedTo(null, member)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> operators.isAssignedTo(operator, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> operators.findActiveByMember(null)).isInstanceOf(NullPointerException.class);
    }

    private void grant(MemberId member) {
        jdbc.sql(GRANT_SQL.replace("<회원 UUID>", member.toString())).update();
    }
}
