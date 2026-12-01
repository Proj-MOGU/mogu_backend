package com.mogu.common.auth;

import com.mogu.auth.infrastructure.OperatorAuthentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

/** {@code @WithLoginOperator("00000000-0000-7000-8000-000000000001")}의 인증 컨텍스트를 생성한다. */
public class WithLoginOperatorSecurityContextFactory implements WithSecurityContextFactory<WithLoginOperator> {
    @Override
    public SecurityContext createSecurityContext(WithLoginOperator annotation) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new OperatorAuthentication(OperatorId.from(annotation.value())));
        return context;
    }
}
