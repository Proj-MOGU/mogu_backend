package com.mogu.report.domain;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ReportErrorCode implements ErrorCode {
    REPORT_INVALID_REPORT_IDS(HttpStatus.BAD_REQUEST, "기각할 신고 목록이 올바르지 않습니다."),
    REPORT_INVALID_REASON(HttpStatus.BAD_REQUEST, "기각 사유가 올바르지 않습니다."),
    REPORT_OPERATOR_CONFLICT_OF_INTEREST(HttpStatus.FORBIDDEN, "운영자의 이해 충돌로 처리할 수 없습니다."),
    REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "신고를 찾을 수 없습니다."),
    REPORT_ALREADY_DECIDED(HttpStatus.CONFLICT, "이미 판단된 신고입니다."),
    REPORT_SELF_REPORT(HttpStatus.BAD_REQUEST, "자기 자신을 신고할 수 없습니다."),
    REPORT_INVALID_DETAIL(HttpStatus.BAD_REQUEST, "신고 상세 내용이 올바르지 않습니다."),
    REPORT_INVALID_INPUT(HttpStatus.BAD_REQUEST, "신고 기록의 필수값이 올바르지 않습니다.");
    private final HttpStatus status;
    private final String message;

    ReportErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
