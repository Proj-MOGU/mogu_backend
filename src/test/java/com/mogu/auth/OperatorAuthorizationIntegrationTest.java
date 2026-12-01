package com.mogu.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mogu.auth.application.NonceService;
import com.mogu.auth.domain.AccountStatus;
import com.mogu.auth.support.LoginIntegrationSupport;
import com.mogu.auth.support.MutableAuthClock;
import com.mogu.common.auth.*;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@Import(OperatorAuthorizationIntegrationTest.AdminController.class)
class OperatorAuthorizationIntegrationTest extends LoginIntegrationSupport {
    @TestBean(name = "authClock", methodName = "mutableClock", enforceOverride = true)
    private Clock testClock;

    static Clock mutableClock() {
        return new MutableAuthClock();
    }

    @Autowired
    OperatorAuthorizationIntegrationTest(
            MockMvc mvc, JdbcClient jdbc, NonceService nonces, @Qualifier("authClock") Clock clock, JsonMapper json) {
        super(mvc, jdbc, nonces, clock, json);
    }

    @org.junit.jupiter.api.BeforeEach
    void resetClock() {
        ((MutableAuthClock) clock).reset();
    }

    @Test
    @DisplayName("운영 요청은 회원 ID 대신 운영자 ID만 응답하고 권한 회수는 다음 요청에 반영된다")
    void authorizesAndObservesRevocation() throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        var member = account(subject, AccountStatus.ACTIVE, null);
        var operator = grant(member);
        var access = successfulLogin(subject).get("accessToken").asText();
        assertThat(operator.value()).isNotEqualTo(member.value());
        // when / then
        request(access)
                .andExpect(status().isOk())
                .andExpect(content().string(operator.toString()))
                .andExpect(header().string("Cache-Control", "no-store"));
        jdbc.sql("UPDATE auth_operator SET revoked_at = now() WHERE member_id = :member AND revoked_at IS NULL")
                .param("member", member.value())
                .update();
        request(access)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    @DisplayName("운영 권한 없는 회원은 거절한다")
    void rejectsOrdinaryMember() throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        account(subject, AccountStatus.ACTIVE, null);
        var access = successfulLogin(subject).get("accessToken").asText();
        // when / then
        request(access)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"));
    }

    @Test
    @DisplayName("제재 중에는 거절하고 제재 종료 시각부터 허용하며 탈퇴하면 거절한다")
    void checksAccountStateOnEveryRequest() throws Exception {
        // given
        var subject = UUID.randomUUID().toString();
        var member = account(subject, AccountStatus.ACTIVE, null);
        grant(member);
        var access = successfulLogin(subject).get("accessToken").asText();
        jdbc.sql("UPDATE auth_account SET status = 'SANCTIONED', sanctioned_until = :until WHERE member_id = :member")
                .param("until", clock.instant().plusSeconds(60).atOffset(java.time.ZoneOffset.UTC))
                .param("member", member.value())
                .update();
        // when / then
        request(access)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"));
        ((MutableAuthClock) clock).advance(Duration.ofSeconds(60));
        request(access).andExpect(status().isOk());
        jdbc.sql("UPDATE auth_account SET status = 'WITHDRAWN', sanctioned_until = NULL, withdrawn_at = now()"
                        + " WHERE member_id = :member")
                .param("member", member.value())
                .update();
        request(access)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"));
    }

    @Test
    @DisplayName("토큰이 없거나 잘못되었거나 가입 대기 토큰이면 401을 반환한다")
    void rejectsMissingInvalidAndRegistrationTokens() throws Exception {
        // given
        var pending = successfulLogin(UUID.randomUUID().toString())
                .get("registrationToken")
                .asText();
        // when / then
        mvc.perform(get("/api/admin/__test/whoami")).andExpect(status().isUnauthorized());
        request("invalid").andExpect(status().isUnauthorized());
        request(pending).andExpect(status().isUnauthorized());
    }

    private ResultActions request(String token) throws Exception {
        return mvc.perform(get("/api/admin/__test/whoami").header("Authorization", "Bearer " + token));
    }

    private OperatorId grant(MemberId member) {
        var operator = new OperatorId(UUID.randomUUID());
        jdbc.sql("INSERT INTO auth_operator(operator_id, member_id, granted_at) VALUES (:operator, :member, now())")
                .param("operator", operator.value())
                .param("member", member.value())
                .update();
        return operator;
    }

    @Hidden
    @RestController
    static class AdminController {
        private final CurrentMember currentMember;

        AdminController(CurrentMember currentMember) {
            this.currentMember = currentMember;
        }

        @GetMapping("/api/admin/__test/whoami")
        String whoami(@LoginOperator OperatorId operator) {
            assertThat(currentMember.find()).isEmpty();
            return operator.toString();
        }
    }
}
