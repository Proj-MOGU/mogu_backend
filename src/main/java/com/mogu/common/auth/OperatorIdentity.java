package com.mogu.common.auth;

/**
 * 운영자와 회원이 같은 사람인지 확인하는 공통 계약이다.
 * 운영자의 {@link MemberId} 자체는 제공하지 않는다.
 *
 * <pre>{@code
 * @Service
 * public class ConflictOfInterestService {
 *     private final OperatorIdentity operatorIdentity;
 *
 *     public ConflictOfInterestService(OperatorIdentity operatorIdentity) {
 *         this.operatorIdentity = operatorIdentity;
 *     }
 *
 *     public boolean hasConflict(OperatorId operatorId, MemberId memberId) {
 *         return operatorIdentity.isSameMember(operatorId, memberId);
 *     }
 * }
 * }</pre>
 */
public interface OperatorIdentity {
    /**
     * @return 그 운영자 ID가 그 회원에게 부여된 것이면 true. 권한 회수 여부와 관계없이 과거 운영자도 같은 사람이다.
     * @throws NullPointerException 둘 중 하나의 인자가 null인 경우
     */
    boolean isSameMember(OperatorId operatorId, MemberId memberId);
}
