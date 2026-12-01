package com.mogu.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.mogu.auth.application.OperatorAuthorizer;
import com.mogu.common.auth.*;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

class OperatorAuthorizationFilterTest {
    private final OperatorAuthorizer authorizer = mock(OperatorAuthorizer.class);
    private final OperatorAuthorizationFilter filter =
            new OperatorAuthorizationFilter(authorizer, JsonMapper.builder().build());

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/admin", "/api/admin/", "/api/admin/x"})
    @DisplayName("운영 경로의 권한 없는 회원은 JSON 403으로 중단한다")
    void rejectsMemberOnAdminPaths(String path) throws Exception {
        // given
        var member = new MemberId(UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(new MemberAuthentication(member));
        when(authorizer.findActiveOperator(member)).thenReturn(Optional.empty());
        var request = new MockHttpServletRequest("GET", "/app" + path);
        request.setContextPath("/app");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        // when
        filter.doFilter(request, response, chain);
        // then
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getContentAsString()).contains("AUTH_OPERATOR_REQUIRED");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("새 보안 컨텍스트에는 운영자 주체만 남기고 회원 컨텍스트를 수정하지 않는다")
    void replacesContextWithoutMemberIdentity() throws Exception {
        // given
        var member = new MemberId(UUID.randomUUID());
        var operator = new OperatorId(UUID.randomUUID());
        var original = SecurityContextHolder.createEmptyContext();
        original.setAuthentication(new MemberAuthentication(member));
        SecurityContextHolder.setContext(original);
        when(authorizer.findActiveOperator(member)).thenReturn(Optional.of(operator));
        // when
        filter.doFilter(
                new MockHttpServletRequest("GET", "/api/admin/x"),
                new MockHttpServletResponse(),
                (request, response) -> {
                    // then
                    assertThat(SecurityContextHolder.getContext()).isNotSameAs(original);
                    var auth = SecurityContextHolder.getContext().getAuthentication();
                    assertThat(auth).isInstanceOf(OperatorAuthentication.class);
                    assertThat(auth.getPrincipal()).isEqualTo(operator);
                    assertThat(auth.getAuthorities()).isEmpty();
                    assertThat(new SecurityContextCurrentMember().find()).isEmpty();
                });
        assertThat(original.getAuthentication().getPrincipal()).isEqualTo(member);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/administrator/x", "/test/member"})
    @DisplayName("운영 경로가 아니면 DB를 조회하지 않는다")
    void ignoresOtherPaths(String path) throws Exception {
        // given
        SecurityContextHolder.getContext().setAuthentication(new MemberAuthentication(new MemberId(UUID.randomUUID())));
        var chain = new MockFilterChain();
        // when
        filter.doFilter(new MockHttpServletRequest("GET", path), new MockHttpServletResponse(), chain);
        // then
        assertThat(chain.getRequest()).isNotNull();
        verifyNoInteractions(authorizer);
    }

    @Test
    @DisplayName("테스트 운영자 인증과 인증 없는 요청은 DB 조회 없이 다음 필터로 넘긴다")
    void passesOperatorAndMissingAuthentication() throws Exception {
        // given
        var authentication = new OperatorAuthentication(new OperatorId(UUID.randomUUID()));
        // when / then
        for (var auth : new org.springframework.security.core.Authentication[] {authentication, null}) {
            SecurityContextHolder.getContext().setAuthentication(auth);
            var chain = new MockFilterChain();
            filter.doFilter(new MockHttpServletRequest("GET", "/api/admin/x"), new MockHttpServletResponse(), chain);
            assertThat(chain.getRequest()).isNotNull();
        }
        verifyNoInteractions(authorizer);
    }
}
