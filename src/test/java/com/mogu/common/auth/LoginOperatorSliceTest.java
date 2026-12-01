package com.mogu.common.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mogu.auth.infrastructure.JsonAuthenticationEntryPoint;
import com.mogu.auth.infrastructure.JwtKeyConfig;
import com.mogu.auth.infrastructure.MemberAuthenticationConverter;
import com.mogu.auth.infrastructure.PendingRegistrationAuthenticationConverter;
import com.mogu.auth.infrastructure.PiiKeyConfig;
import com.mogu.auth.infrastructure.RegistrationKeyConfig;
import com.mogu.auth.infrastructure.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(LoginOperatorSliceTest.DummyController.class)
@ActiveProfiles("test")
@Import({
    PiiKeyConfig.class,
    SecurityConfig.class,
    RegistrationKeyConfig.class,
    PendingRegistrationAuthenticationConverter.class,
    JwtKeyConfig.class,
    MemberAuthenticationConverter.class,
    JsonAuthenticationEntryPoint.class,
    LoginOperatorSliceTest.DummyController.class
})
class LoginOperatorSliceTest {
    private final MockMvc mvc;

    @Autowired
    LoginOperatorSliceTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    @DisplayName("DB 없는 MVC 슬라이스에서 운영자 ID를 받고 회원 ID는 노출하지 않는다")
    @WithLoginOperator("00000000-0000-7000-8000-000000000002")
    void resolvesOperatorWithoutDatabase() throws Exception {
        // given
        var memberId = "00000000-0000-7000-8000-000000000002";
        var request = get("/api/admin/__test/operator-slice");
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.currentMember").value("none"))
                .andExpect(jsonPath("$.loginMember").value(memberId));
    }

    @Test
    @DisplayName("회원 인증만 있는 슬라이스에서는 운영자 인자를 받을 수 없다")
    @WithLoginMember
    void rejectsMemberAuthentication() throws Exception {
        // given
        var request = get("/api/admin/__test/operator-slice");
        // when / then
        mvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"));
    }

    @io.swagger.v3.oas.annotations.Hidden
    @RestController
    static class DummyController {
        private final CurrentMember currentMember;

        DummyController(CurrentMember currentMember) {
            this.currentMember = currentMember;
        }

        @GetMapping("/api/admin/__test/operator-slice")
        CurrentMemberResponse current(@LoginOperator OperatorId memberId) {
            return new CurrentMemberResponse(
                    currentMember.find().map(MemberId::toString).orElse("none"), memberId.toString());
        }
    }

    record CurrentMemberResponse(String currentMember, String loginMember) {}
}
