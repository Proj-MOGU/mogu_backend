package com.mogu.post.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record CreatePostResponse(
        @Schema(description = "서버가 생성한 모집 글 식별자", example = "00000000-0000-4000-8000-000000000001")
        UUID postId) {}
