package com.mogu.common.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * {@code /api/admin/} 아래 컨트롤러에서 서버가 확인한 운영자 ID를 받는다.
 * 사용 예: {@code public void dispose(@LoginOperator OperatorId operatorId)}.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LoginOperator {}
