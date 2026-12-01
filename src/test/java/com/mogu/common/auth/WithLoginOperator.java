package com.mogu.common.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.test.context.support.WithSecurityContext;

/**
 * 운영자 인증이 필요한 MVC 테스트에 사용한다.
 * <pre>{@code @Test @WithLoginOperator("00000000-0000-7000-8000-000000000001")
 * void findsMyGroups() { ... }}</pre>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WithSecurityContext(factory = WithLoginOperatorSecurityContextFactory.class)
public @interface WithLoginOperator {
    String value() default "00000000-0000-7000-8000-000000000001";
}
