package com.mogu.payment.infrastructure;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaPaymentRequestRepository extends JpaRepository<PaymentRequestJpaEntity, UUID> {
    Optional<PaymentRequestJpaEntity> findBySourceEventId(UUID sourceEventId);

    Optional<PaymentRequestJpaEntity> findByParticipationIdAndCycleDate(UUID participationId, LocalDate cycleDate);
}
