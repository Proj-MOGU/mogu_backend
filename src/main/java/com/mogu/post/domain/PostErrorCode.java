package com.mogu.post.domain;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PostErrorCode implements ErrorCode {
    CREATE_TOO_FREQUENT("글은 1분에 1개까지 등록할 수 있습니다. 잠시 뒤 다시 시도해 주세요."),
    DAILY_LIMIT_EXCEEDED("글은 24시간에 10개까지 등록할 수 있습니다."),
    ACTIVE_LIMIT_EXCEEDED("모집 중인 글은 한 사람당 5개까지 둘 수 있습니다."),
    DUPLICATED("24시간 안에 같은 제목과 본문으로 등록한 글이 있습니다."),
    FORBIDDEN_WORD_TITLE("제목에 쓸 수 없는 단어가 있습니다."),
    FORBIDDEN_WORD_BODY("본문에 쓸 수 없는 단어가 있습니다."),
    FORBIDDEN_WORD_PRODUCT_NAME("상품명에 쓸 수 없는 단어가 있습니다."),
    FORBIDDEN_WORD_STORE_NAME("가게 이름에 쓸 수 없는 단어가 있습니다."),
    FORBIDDEN_WORD_PLACE_NAME("장소 이름에 쓸 수 없는 단어가 있습니다."),
    EXTERNAL_CONTACT_TITLE("제목에 전화번호, 링크, 메신저 아이디를 넣을 수 없습니다. 연락은 채팅을 이용해 주세요."),
    EXTERNAL_CONTACT_BODY("본문에 전화번호, 링크, 메신저 아이디를 넣을 수 없습니다. 연락은 채팅을 이용해 주세요."),
    PROHIBITED_ITEM_PRODUCT_NAME("상품명에 거래할 수 없는 품목이 있습니다."),
    PROHIBITED_ITEM_BODY("본문에 거래할 수 없는 품목이 있습니다."),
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
        return switch (this) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CREATE_TOO_FREQUENT, DAILY_LIMIT_EXCEEDED -> HttpStatus.TOO_MANY_REQUESTS;
            case ACTIVE_LIMIT_EXCEEDED, DUPLICATED -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
    }

    @Override
    public String message() {
        return message;
    }
}
