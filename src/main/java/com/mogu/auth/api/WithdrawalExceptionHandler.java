package com.mogu.auth.api;

import com.mogu.auth.domain.AuthErrorCode;
import com.mogu.common.error.BusinessException;
import com.mogu.common.error.ErrorResponse;
import com.mogu.common.error.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = WithdrawalController.class)
public class WithdrawalExceptionHandler {
    private final GlobalExceptionHandler handler;

    public WithdrawalExceptionHandler(GlobalExceptionHandler handler) {
        this.handler = handler;
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(
            BusinessException exception, HttpServletRequest request) {
        var response = handler.handleBusinessException(exception, request);
        if (exception.errorCode() != AuthErrorCode.RETRY_LATER) return response;
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(response.getBody());
    }
}
