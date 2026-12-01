package com.mogu.auth.infrastructure;

import com.mogu.auth.application.OperatorAuthorizer;
import com.mogu.auth.domain.AuthErrorCode;
import com.mogu.common.error.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/** Bearer 인증 뒤 보안 체인에서만 생성한다. 운영 권한을 요청마다 DB에서 확인한다. */
public final class OperatorAuthorizationFilter extends OncePerRequestFilter {
    private final OperatorAuthorizer authorizer;
    private final JsonMapper mapper;

    public OperatorAuthorizationFilter(OperatorAuthorizer authorizer, JsonMapper mapper) {
        this.authorizer = authorizer;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (path.isEmpty())
            path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.equals("/api/admin") || path.startsWith("/api/admin/")) {
            response.setHeader("Cache-Control", "no-store");
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof MemberAuthentication member && member.isAuthenticated()) {
                var operator = authorizer.findActiveOperator(member.getPrincipal());
                if (operator.isEmpty()) {
                    response.setStatus(403);
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ErrorResponse.of(AuthErrorCode.OPERATOR_REQUIRED));
                    return;
                }
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new OperatorAuthentication(operator.get()));
                SecurityContextHolder.setContext(context);
            }
        }
        chain.doFilter(request, response);
    }
}
