package com.mogu.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.*;
import io.swagger.v3.oas.annotations.Hidden;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;

class AdminMappingValidatorTest {
    private final WebApplicationContextRunner runner =
            new WebApplicationContextRunner().withUserConfiguration(Mvc.class).withBean(AdminMappingValidator.class);

    @Test
    @DisplayName("일반 경로의 운영자 인자는 기동을 막는다")
    void rejectsOperatorOutsideAdmin() {
        // given / when / then
        runner.withBean(Outside.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("/api/x")
                    .hasMessageContaining("Outside");
        });
    }

    @Test
    @DisplayName("운영 경로의 회원 인자는 기동을 막는다")
    void rejectsMemberInsideAdmin() {
        // given / when / then
        runner.withBean(Member.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("/api/admin/x")
                    .hasMessageContaining("Member");
        });
    }

    @Test
    @DisplayName("운영 경로에서 운영자 인자는 허용한다")
    void acceptsOperatorInsideAdmin() {
        // given / when / then
        runner.withBean(Valid.class).run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    @DisplayName("여러 매핑 중 하나라도 일반 경로이면 운영자 인자를 거부한다")
    void rejectsMixedPaths() {
        // given / when / then
        runner.withBean(Mixed.class).run(context -> assertThat(context).hasFailed());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Mvc {
        @Bean
        org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
                requestMappingHandlerMapping() {
            return new org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping() {
                @Override
                protected boolean isHandler(Class<?> type) {
                    return type == Outside.class || type == Member.class || type == Valid.class || type == Mixed.class;
                }
            };
        }
    }

    // 직접 등록한 빈만 핸들러로 인식한다. 컴포넌트 스캔 대상은 아니다.
    @Hidden
    private static class Outside {
        @GetMapping("/api/x")
        void handle(@LoginOperator OperatorId id) {}
    }

    @Hidden
    private static class Member {
        @GetMapping("/api/admin/x")
        void handle(@LoginMember MemberId id) {}
    }

    @Hidden
    private static class Valid {
        @GetMapping("/api/admin/x")
        void handle(@LoginOperator OperatorId id) {}
    }

    @Hidden
    private static class Mixed {
        @GetMapping({"/api/admin/x", "/api/x"})
        void handle(@LoginOperator OperatorId id) {}
    }
}
