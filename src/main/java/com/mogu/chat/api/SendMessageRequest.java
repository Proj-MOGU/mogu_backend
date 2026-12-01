package com.mogu.chat.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record SendMessageRequest(
        @Schema(description = "재전송 시 그대로 사용하는 메시지 키", example = "00000000-0000-4000-8000-000000000039")
        @NotNull(message = "메시지 키를 입력해 주세요.")
        UUID clientMessageKey,

        @Schema(description = "텍스트 메시지 내용", example = "안녕하세요. 수령 장소를 확인해 주세요.")
        @NotBlank(message = "메시지 내용을 입력해 주세요.")
        @Size(min = 1, max = 1000, message = "메시지는 1~1000자여야 합니다.")
        String content) {}
