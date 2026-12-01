package com.mogu.payment.infrastructure;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.payment.domain.CloseReason;
import com.mogu.payment.domain.PaymentAttemptStatus;
import com.mogu.payment.domain.PaymentRequest;
import jakarta.persistence.EntityManager;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PaymentRequestRepositoryAdapterTest {
    enum InvalidCreation {
        ATTEMPT_STARTED,
        SUCCEEDED,
        CLOSED,
        CLOSING,
        REOPENED
    }

    @ParameterizedTest
    @EnumSource(InvalidCreation.class)
    @DisplayName("막 연 상태가 아닌 요청의 생성은 데이터베이스 접근 전에 거절한다")
    void rejectsNonNewRequestBeforeDatabaseAccess(InvalidCreation invalid) {
        // Given
        var request = original();
        switch (invalid) {
            case ATTEMPT_STARTED -> request.startAttempt(attemptId(), NOW);
            case SUCCEEDED -> {
                var attempt = request.startAttempt(attemptId(), NOW);
                request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
            }
            case CLOSED -> request.requestClose(CloseReason.DISSOLVED, NOW);
            case CLOSING, REOPENED ->
                request = PaymentRequest.reconstitute(
                        request.id(),
                        request.kind(),
                        request.groupType(),
                        request.groupId(),
                        request.postId(),
                        request.participationId(),
                        request.memberId(),
                        request.sourceEventId(),
                        request.cycleDate(),
                        request.originalRequestId(),
                        request.amount(),
                        request.deadline(),
                        request.status(),
                        null,
                        invalid == InvalidCreation.CLOSING ? CloseReason.DISSOLVED : null,
                        invalid == InvalidCreation.REOPENED,
                        request.createdAt(),
                        null,
                        false,
                        0,
                        List.of());
        }
        var adapter = new PaymentRequestRepositoryAdapter(
                failOnAccess(EntityManager.class), failOnAccess(JpaPaymentRequestRepository.class));
        var invalidRequest = request;
        // When / Then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> adapter.create(invalidRequest))
                .withMessage("create accepts only a newly opened payment request");
    }

    private static <T> T failOnAccess(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            throw new AssertionError("unexpected database access: " + method.getName());
        }));
    }
}
