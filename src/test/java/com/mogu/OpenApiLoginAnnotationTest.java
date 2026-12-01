package com.mogu;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.auth.api.PendingRegistration;
import com.mogu.auth.infrastructure.AuthWebConfig;
import com.mogu.common.auth.LoginMember;
import com.mogu.common.auth.LoginOperator;
import com.mogu.common.config.OpenApiConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.SpringDocAnnotationsUtils;
import org.springframework.core.MethodParameter;

class OpenApiLoginAnnotationTest {
    @Test
    @DisplayName("공통 설정은 회원과 운영자 주입 어노테이션을 springdoc에서 무시한다")
    void ignoresLoginMemberAndOperatorAnnotations() throws Exception {
        // given
        Class.forName(OpenApiConfig.class.getName());
        var method = Parameters.class.getDeclaredMethod("login", String.class, String.class, String.class);

        // when / then
        assertThat(SpringDocAnnotationsUtils.isAnnotationToIgnore(new MethodParameter(method, 0)))
                .isTrue();
        assertThat(SpringDocAnnotationsUtils.isAnnotationToIgnore(new MethodParameter(method, 1)))
                .isTrue();
        assertThat(SpringDocAnnotationsUtils.isAnnotationToIgnore(new MethodParameter(method, 2)))
                .isFalse();
    }

    @Test
    @DisplayName("인증 웹 설정은 가입 대기 주입 어노테이션을 springdoc에서 무시한다")
    void ignoresPendingRegistrationAnnotation() throws Exception {
        // given
        Class.forName(AuthWebConfig.class.getName());
        var method = Parameters.class.getDeclaredMethod("pending", String.class);

        // when / then
        assertThat(SpringDocAnnotationsUtils.isAnnotationToIgnore(new MethodParameter(method, 0)))
                .isTrue();
    }

    private static class Parameters {
        void login(@LoginMember String member, @LoginOperator String operator, String memberId) {}

        void pending(@PendingRegistration String identity) {}
    }
}
