package com.mogu.common.auth;

/**
 * 운영자 소셜 재인증. 처분 종류와 관계없으며 어떤 처분에 부를지는 호출하는 도메인이 정한다.
 * 호출하는 쪽의 {@code @Transactional} 안에서 처분 저장보다 먼저 호출해야 한다.
 * 처분이 롤백되면 nonce 소모도 롤백되어 같은 ID Token으로 다시 시도할 수 있다.
 * 요청 본문 필드는 탈퇴 API와 같은 {@code provider}, {@code idToken}을 권한다.
 * 앱은 {@code POST /api/auth/nonce}로 새 nonce를 받아 소셜 로그인을 다시 한다.
 *
 * <pre>{@code
 * @Transactional
 * public void dispose(OperatorId operatorId, String provider, String idToken) {
 *     reauthentication.confirm(operatorId, provider, idToken);
 *     dispositions.save(...);
 * }
 * }</pre>
 *
 * 실패하면 {@code BusinessException}이 발생한다:
 * 403 {@code AUTH_REAUTHENTICATION_FAILED}, 403 {@code AUTH_OPERATOR_REQUIRED},
 * 400 {@code AUTH_UNSUPPORTED_PROVIDER}, 503 {@code AUTH_PROVIDER_UNAVAILABLE}.
 */
public interface OperatorReauthentication {
    void confirm(OperatorId operatorId, String provider, String idToken);
}
