package com.mogu.auth.infrastructure;

import com.mogu.auth.domain.AuthErrorCode;
import com.mogu.common.auth.LoginOperator;
import com.mogu.common.auth.OperatorId;
import com.mogu.common.error.BusinessException;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

public class LoginOperatorArgumentResolver implements HandlerMethodArgumentResolver {
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginOperator.class)
                && parameter.getParameterType() == OperatorId.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer container,
            NativeWebRequest request,
            WebDataBinderFactory factory) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof OperatorAuthentication operator && operator.isAuthenticated())
            return operator.getPrincipal();
        throw new BusinessException(AuthErrorCode.OPERATOR_REQUIRED);
    }
}
