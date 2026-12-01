package com.mogu.post.api;

import com.mogu.common.auth.LoginMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.error.ErrorResponse;
import com.mogu.post.application.RecruitmentPostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/posts")
@Tag(name = "모집 글")
public class PostController {
    private final RecruitmentPostService service;

    public PostController(RecruitmentPostService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(
            summary = "공동구매·배달 모집 글 등록",
            description = "작성자·현재 인원·상태는 서버가 정한다. 주거지 이름과 좌표는 조회 응답에 포함하지 않는다. "
                    + "등록 간격 1분, 24시간 10개, 모집 중 5개, 24시간 안 같은 글 금지. 삭제 글도 센다.")
    @ApiResponse(responseCode = "201", description = "등록 성공. Location에 단건 조회 경로")
    @ApiResponse(
            responseCode = "400",
            description = "COMMON_INVALID_INPUT, POST_INVALID_TITLE, POST_INVALID_BODY, POST_INVALID_CAPACITY,"
                    + " POST_INVALID_SHARE_PRICE, POST_INVALID_DEADLINE, POST_TYPE_MISMATCH, POST_INVALID_PRODUCT_NAME,"
                    + " POST_INVALID_STORE_NAME, POST_INVALID_PLACE_NAME, POST_INVALID_COORDINATES,"
                    + " POST_FORBIDDEN_WORD_TITLE, POST_FORBIDDEN_WORD_BODY, POST_FORBIDDEN_WORD_PRODUCT_NAME,"
                    + " POST_FORBIDDEN_WORD_STORE_NAME, POST_FORBIDDEN_WORD_PLACE_NAME, POST_EXTERNAL_CONTACT_TITLE,"
                    + " POST_EXTERNAL_CONTACT_BODY, POST_PROHIBITED_ITEM_PRODUCT_NAME, POST_PROHIBITED_ITEM_BODY",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "POST_ACTIVE_LIMIT_EXCEEDED, POST_DUPLICATED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "429",
            description = "POST_CREATE_TOO_FREQUENT, POST_DAILY_LIMIT_EXCEEDED",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<CreatePostResponse> createPost(
            @Parameter(hidden = true) @LoginMember MemberId memberId, @Valid @RequestBody CreatePostRequest request) {
        UUID id = service.createPost(memberId, request.toDraft()).value();
        return ResponseEntity.created(URI.create("/api/posts/" + id)).body(new CreatePostResponse(id));
    }

    @GetMapping("/{postId}")
    @Operation(summary = "모집 글 단건 조회", description = "마감 시각부터 CLOSED로 표시한다. 주거지는 placeType만 제공한다.")
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "없거나 삭제된 글 또는 UUID가 아닌 ID (POST_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public PostResponse getPost(
            @Parameter(hidden = true) @LoginMember MemberId memberId,
            @Parameter(description = "모집 글 UUID", example = "00000000-0000-4000-8000-000000000001") @PathVariable
                    String postId) {
        return PostResponse.from(service.getPost(postId));
    }
}
