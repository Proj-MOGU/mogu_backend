package com.mogu.auth.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import java.util.Optional;

public interface OperatorRepository {
    /** 회수 여부와 관계없이 그 운영자 ID가 그 회원의 것인지 확인한다. */
    boolean isAssignedTo(OperatorId operatorId, MemberId memberId);

    /** 계정 상태와 관계없이 회수되지 않은 운영 권한의 ID를 조회한다. */
    Optional<OperatorId> findActiveByMember(MemberId memberId);
    /** 인증 도메인 내부 재인증용: 회수되지 않은 운영자의 회원을 조회한다. */
    Optional<MemberId> findActiveMemberByOperator(OperatorId operatorId);
}
