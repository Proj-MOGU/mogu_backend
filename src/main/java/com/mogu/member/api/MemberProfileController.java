package com.mogu.member.api;

import com.mogu.common.auth.LoginMember;
import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.error.ErrorResponse;
import com.mogu.member.application.MemberProfileService;
import com.mogu.member.application.ProfileImageService;
import com.mogu.member.application.UpdateMyProfileCommand;
import com.mogu.member.domain.MemberErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
@Tag(name = "회원", description = "회원 프로필 조회·입력·수정")
public class MemberProfileController {
    private final MemberProfileService service;
    private final ProfileImageService profileImageService;

    public MemberProfileController(MemberProfileService service, ProfileImageService profileImageService) {
        this.service = service;
        this.profileImageService = profileImageService;
    }

    @GetMapping("/me")
    @Operation(
            summary = "내 프로필 조회",
            description = "가입 직후 닉네임 입력 전이면 completed=false이고 nickname은 생략됩니다. "
                    + "nicknameChangeableAt은 지금 닉네임을 바꿀 수 없을 때만 포함됩니다.")
    @ApiResponse(responseCode = "200", description = "내 프로필 조회 성공")
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public MyProfileResponse getMyProfile(@LoginMember MemberId memberId) {
        return MyProfileResponse.from(service.getMyProfile(memberId));
    }

    @PutMapping("/me")
    @Operation(
            summary = "내 프로필 입력·수정",
            description =
                    "닉네임은 필수이며 30일에 한 번만 바꿀 수 있습니다. 처음 입력은 변경 횟수에 포함하지 않습니다. " + "PUT 요청이므로 bio를 생략하면 기존 한줄소개가 지워집니다.")
    @ApiResponse(responseCode = "200", description = "내 프로필 입력·수정 성공")
    @ApiResponse(
            responseCode = "400",
            description = "입력값 오류 (COMMON_INVALID_INPUT, MEMBER_INVALID_NICKNAME, MEMBER_RESERVED_NICKNAME,"
                    + " MEMBER_INVALID_BIO)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "닉네임 중복 또는 변경 주기 위반 (MEMBER_DUPLICATE_NICKNAME, MEMBER_NICKNAME_CHANGE_TOO_SOON). "
                    + "탈퇴한 회원의 닉네임은 30일 동안 쓸 수 없습니다 (MEMBER_DUPLICATE_NICKNAME).",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public MyProfileResponse updateMyProfile(
            @LoginMember MemberId memberId, @Valid @RequestBody UpdateMyProfileRequest request) {
        return MyProfileResponse.from(
                service.updateMyProfile(new UpdateMyProfileCommand(memberId, request.nickname(), request.bio())));
    }

    @GetMapping("/{memberId}")
    @Operation(
            summary = "다른 회원 프로필 조회",
            description = "회원 ID와 공개 항목인 닉네임, 한줄소개, 프로필 사진 조회 주소를 반환합니다. "
                    + "없는 회원, 닉네임 입력 전 회원, UUID 형식이 아닌 값은 모두 같은 404 오류를 반환합니다.")
    @ApiResponse(responseCode = "200", description = "다른 회원 프로필 조회 성공")
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public PublicProfileResponse getPublicProfile(
            @Parameter(description = "조회할 회원 ID (UUID)", example = "0193a5b0-7c1e-7d2a-9f00-1a2b3c4d5e6f") @PathVariable
                    String memberId) {
        MemberId id;
        try {
            id = MemberId.from(memberId);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(MemberErrorCode.PROFILE_NOT_FOUND);
        }
        return PublicProfileResponse.from(service.getPublicProfile(id));
    }

    @PostMapping("/me/profile-image/upload-url")
    @Operation(
            summary = "프로필 사진 업로드 주소 발급",
            description = "1. 업로드 주소를 받습니다. 2. 저장소에 PUT으로 사진을 보내며 uploadHeaders를 그대로 사용합니다. 3. objectKey로 사진을"
                    + " 확정합니다. 미완성 프로필도 JPEG, PNG, WEBP를 5MB까지 올릴 수 있습니다.")
    @ApiResponse(responseCode = "200", description = "업로드 주소 발급 성공")
    @ApiResponse(
            responseCode = "400",
            description = "입력값 오류 또는 사용할 수 없는 사진 (COMMON_INVALID_INPUT, MEMBER_INVALID_PROFILE_IMAGE)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "503",
            description = "저장소 일시 장애 (MEMBER_PROFILE_IMAGE_STORAGE_UNAVAILABLE)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ProfileImageUploadResponse issueProfileImageUploadUrl(
            @LoginMember MemberId memberId, @Valid @RequestBody ProfileImageUploadRequest request) {
        return ProfileImageUploadResponse.from(
                profileImageService.issueUploadUrl(memberId, request.contentType(), request.contentLength()));
    }

    @PutMapping("/me/profile-image")
    @Operation(
            summary = "프로필 사진 확정",
            description = "1. 업로드 주소를 받습니다. 2. 저장소에 PUT으로 사진을 보내며 uploadHeaders를 그대로 사용합니다. 3. objectKey로 사진을"
                    + " 확정합니다. 서버가 본인에게 발급한 키만 한 번 확정할 수 있습니다. 저장소의 크기·형식·파일 서명을 검사합니다."
                    + " 서버가 사진을 복사해 저장한다. 같은 업로드 주소로 다시 올려도 프로필 사진은 바뀌지 않는다")
    @ApiResponse(responseCode = "200", description = "사진 확정 성공: 내 프로필")
    @ApiResponse(
            responseCode = "400",
            description = "입력값 오류 또는 사용할 수 없는 사진 (COMMON_INVALID_INPUT, MEMBER_INVALID_PROFILE_IMAGE)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "503",
            description = "저장소 일시 장애 (MEMBER_PROFILE_IMAGE_STORAGE_UNAVAILABLE)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public MyProfileResponse confirmProfileImage(
            @LoginMember MemberId memberId, @Valid @RequestBody ConfirmProfileImageRequest request) {
        return MyProfileResponse.from(profileImageService.confirm(memberId, request.objectKey()));
    }

    @DeleteMapping("/me/profile-image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "프로필 사진 삭제",
            description = "1. 업로드 주소를 받습니다. 2. 저장소에 PUT으로 사진을 보내며 uploadHeaders를 그대로 사용합니다. 3. objectKey로 사진을"
                    + " 확정합니다. 확정된 사진을 삭제합니다. 사진이 없어도 204를 반환합니다. 파일은 정리 작업에서 삭제됩니다.")
    @ApiResponse(responseCode = "204", description = "사진 삭제 성공. 사진이 없어도 성공", content = @Content)
    @ApiResponse(
            responseCode = "401",
            description = "로그인 필요 (AUTH_UNAUTHORIZED)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "404",
            description = "회원 프로필 없음 (MEMBER_PROFILE_NOT_FOUND)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public void removeProfileImage(@LoginMember MemberId memberId) {
        profileImageService.remove(memberId);
    }
}
