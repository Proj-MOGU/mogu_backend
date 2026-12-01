package com.mogu.chat.api;

import com.mogu.chat.application.ChatMessageService;
import com.mogu.common.auth.LoginMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.error.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "채팅")
@RestController
@RequestMapping("/api/chat/rooms")
@ApiResponse(
        responseCode = "401",
        description = "로그인 필요 (AUTH_UNAUTHORIZED)",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
public class ChatController {
    private final ChatMessageService service;

    public ChatController(ChatMessageService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "내가 참여 중인 채팅방 목록 조회")
    @ApiResponse(
            responseCode = "200",
            description = "참여 중인 채팅방 목록",
            content =
                    @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = ChatRoomResponse.class))))
    public List<ChatRoomResponse> getRooms(@Parameter(hidden = true) @LoginMember MemberId memberId) {
        return service.getRooms(memberId).stream().map(ChatRoomResponse::from).toList();
    }

    @PostMapping("/{roomId}/messages")
    @Operation(summary = "텍스트 메시지 보내기", description = "현재 참여자만 보낼 수 있습니다. 같은 키의 재전송은 기존 메시지를 반환합니다.")
    @ApiResponse(
            responseCode = "201",
            description = "새 메시지 저장",
            content = @Content(schema = @Schema(implementation = ChatMessageResponse.class)))
    @ApiResponse(
            responseCode = "200",
            description = "같은 메시지 키로 이미 저장된 메시지",
            content = @Content(schema = @Schema(implementation = ChatMessageResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "입력값 오류 (COMMON_INVALID_INPUT)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "현재 참여자가 아님 (CHAT_NOT_ROOM_MEMBER)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "채팅방 없음 (CHAT_ROOM_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "채팅방 종료 (CHAT_ROOM_CLOSED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ChatMessageResponse> send(
            @PathVariable UUID roomId,
            @Parameter(hidden = true) @LoginMember MemberId memberId,
            @Valid @RequestBody SendMessageRequest request) {
        var result = service.send(roomId, memberId, request.clientMessageKey(), request.content());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ChatMessageResponse.from(result.message()));
    }

    @GetMapping("/{roomId}/messages")
    @Operation(
            summary = "채팅 메시지 조회",
            description =
                    "현재 참여 구간 이후의 메시지만 seq 오름차순으로 반환합니다. afterSeq: 이후부터, beforeSeq: 이전 최신부터, 둘 다 없으면 최신 메시지를 선택합니다.")
    @ApiResponse(
            responseCode = "200",
            description = "메시지 목록 (seq 오름차순)",
            content =
                    @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = ChatMessageResponse.class))))
    @ApiResponse(
            responseCode = "400",
            description = "입력값 또는 조회 범위 오류 (COMMON_INVALID_INPUT, CHAT_INVALID_MESSAGE_RANGE)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "현재 참여자가 아님 (CHAT_NOT_ROOM_MEMBER)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "채팅방 없음 (CHAT_ROOM_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public List<ChatMessageResponse> getMessages(
            @PathVariable UUID roomId,
            @Parameter(hidden = true) @LoginMember MemberId memberId,
            @Parameter(description = "이 순서 번호보다 큰 메시지", example = "0") @RequestParam(required = false) Long afterSeq,
            @Parameter(description = "이 순서 번호보다 작은 메시지", example = "100") @RequestParam(required = false)
                    Long beforeSeq,
            @Parameter(description = "조회 개수 (1~100)", example = "50")
                    @RequestParam(defaultValue = "50")
                    @Min(value = 1, message = "조회 개수는 1 이상이어야 합니다.")
                    @Max(value = 100, message = "조회 개수는 100 이하여야 합니다.")
                    int size) {
        return service.getMessages(roomId, memberId, afterSeq, beforeSeq, size).stream()
                .map(ChatMessageResponse::from)
                .toList();
    }
}
