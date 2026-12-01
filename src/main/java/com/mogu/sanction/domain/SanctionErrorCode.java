package com.mogu.sanction.domain;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum SanctionErrorCode implements ErrorCode {
    SANCTION_INVALID_DURATION(HttpStatus.BAD_REQUEST, "처분 기간이 올바르지 않습니다."),
    SANCTION_INVALID_REPORT_IDS(HttpStatus.BAD_REQUEST, "근거 신고 목록이 올바르지 않습니다."),
    SANCTION_INVALID_REASON(HttpStatus.BAD_REQUEST, "처분 또는 해제 사유가 올바르지 않습니다."),
    SANCTION_REAUTHENTICATION_REQUIRED(HttpStatus.BAD_REQUEST, "운영자 재인증이 필요합니다."),
    SANCTION_REPORT_TARGET_MISMATCH(HttpStatus.BAD_REQUEST, "근거 신고의 대상 회원이 다릅니다."),
    SANCTION_OPERATOR_CONFLICT_OF_INTEREST(HttpStatus.FORBIDDEN, "운영자의 이해 충돌로 처리할 수 없습니다."),
    SANCTION_DISPOSITION_NOT_FOUND(HttpStatus.NOT_FOUND, "처분을 찾을 수 없습니다."),
    SANCTION_ALREADY_LIFTED(HttpStatus.CONFLICT, "이미 해제된 처분입니다."),
    SANCTION_NOT_LIFTABLE(HttpStatus.CONFLICT, "해제할 수 없는 처분입니다."),
    SANCTION_INVALID_INPUT(HttpStatus.BAD_REQUEST, "처분 기록의 필수값이 올바르지 않습니다.");
    private final HttpStatus status;
    private final String message;

    SanctionErrorCode(HttpStatus status, String message) {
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
