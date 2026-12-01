package com.mogu.chat.application;

import com.mogu.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ChatErrorCode implements ErrorCode {
    CHAT_ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "채팅방을 찾을 수 없습니다."),
    CHAT_NOT_ROOM_MEMBER(HttpStatus.FORBIDDEN, "채팅방의 현재 참여자가 아닙니다."),
    CHAT_ROOM_CLOSED(HttpStatus.CONFLICT, "종료된 채팅방에는 메시지를 보낼 수 없습니다."),
    CHAT_INVALID_MESSAGE_RANGE(HttpStatus.BAD_REQUEST, "afterSeq와 beforeSeq를 함께 지정할 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    ChatErrorCode(HttpStatus status, String message) {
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
