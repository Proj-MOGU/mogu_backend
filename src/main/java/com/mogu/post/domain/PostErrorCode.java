package com.mogu.post.domain;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PostErrorCode implements ErrorCode {
    NOT_FOUND("모집 글을 찾을 수 없습니다."),
    INVALID_TITLE("제목은 줄바꿈과 제어 문자 없이 2~40자여야 합니다."),
    INVALID_BODY("본문은 줄바꿈 이외의 제어 문자 없이 1~2000자여야 합니다."),
    INVALID_CAPACITY("모집 인원은 2~10명이어야 합니다."),
    INVALID_SHARE_PRICE("1인 분담 금액은 1~500000원이어야 합니다."),
    INVALID_DEADLINE("모집 마감은 등록 10분 후부터 공동구매 14일, 배달 3시간 이내여야 합니다."),
    TYPE_MISMATCH("모집 유형에 맞는 항목만 입력해 주세요."),
    INVALID_PRODUCT_NAME("상품명은 제어 문자 없이 1~40자여야 합니다."),
    INVALID_STORE_NAME("가게 이름은 제어 문자 없이 1~30자여야 합니다."),
    INVALID_PLACE_NAME("장소 이름은 제어 문자 없이 1~40자여야 합니다."),
    INVALID_COORDINATES("위도는 33~39도, 경도는 124~132도여야 합니다.");
    private final String message;

    PostErrorCode(String message) {
        this.message = message;
    }

    @Override
    public String code() {
        return "POST_" + name();
    }

    @Override
    public HttpStatus status() {
        return this == NOT_FOUND ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
    }

    @Override
    public String message() {
        return message;
    }
}
