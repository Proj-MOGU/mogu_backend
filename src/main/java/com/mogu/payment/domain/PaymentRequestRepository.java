package com.mogu.payment.domain;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** 트랜잭션이 롤백되면 그 도메인 객체를 버리고 다시 조회한다. */
public interface PaymentRequestRepository {
    /** OPEN, 시도 0개, 닫기 요청 없음, 재개 안 함인 요청만 받는다. 시도는 create 뒤 update로 저장한다. */
    boolean create(PaymentRequest request);

    Optional<PaymentRequest> findByIdForUpdate(PaymentRequestId id);

    Optional<PaymentRequest> findBySourceEventId(UUID sourceEventId);

    Optional<PaymentRequest> findSubscription(ParticipationId participationId, LocalDate cycleDate);

    void update(PaymentRequest request);
}
