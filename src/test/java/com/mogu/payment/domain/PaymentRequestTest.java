package com.mogu.payment.domain;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentRequestTest {
    @Test
    @DisplayName("식별자는 널을 거절하고 금액은 양수만 허용한다")
    void rejectsInvalidValues() {
        // Given / When / Then
        assertThatIllegalArgumentException().isThrownBy(() -> new PaymentRequestId(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new PaymentAttemptId(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ParticipationId(null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Amount(0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Amount(-1));
    }

    @Test
    @DisplayName("배달과 공동구매의 원래 결제는 사건과 글을 필수로 받는다")
    void requiresOriginalFields() {
        // Given
        var amount = new Amount(1);
        // When / Then
        for (var type : List.of(GroupType.DELIVERY, GroupType.GROUP_PURCHASE)) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> PaymentRequest.openOriginal(
                            requestId(),
                            type,
                            groupId(),
                            null,
                            participationId(),
                            memberId(),
                            UUID.randomUUID(),
                            amount,
                            POLICY,
                            NOW));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> PaymentRequest.openOriginal(
                            requestId(),
                            type,
                            groupId(),
                            postId(),
                            participationId(),
                            memberId(),
                            null,
                            amount,
                            POLICY,
                            NOW));
        }
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openOriginal(
                        requestId(),
                        GroupType.SUBSCRIPTION,
                        groupId(),
                        postId(),
                        participationId(),
                        memberId(),
                        UUID.randomUUID(),
                        amount,
                        POLICY,
                        NOW));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openOriginal(
                        null,
                        GroupType.DELIVERY,
                        groupId(),
                        postId(),
                        participationId(),
                        memberId(),
                        UUID.randomUUID(),
                        amount,
                        POLICY,
                        NOW));
    }

    @Test
    @DisplayName("구독은 주기 날짜가 필수이고 차액은 원래 요청과 사건과 글이 필수이다")
    void requiresSubscriptionAndDifferenceFields() {
        // Given
        var amount = new Amount(1);
        // When / Then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openSubscription(
                        requestId(), groupId(), participationId(), memberId(), null, amount, POLICY, NOW));
        for (var type : List.of(GroupType.DELIVERY, GroupType.GROUP_PURCHASE)) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> PaymentRequest.openDifference(
                            requestId(),
                            type,
                            groupId(),
                            postId(),
                            participationId(),
                            memberId(),
                            UUID.randomUUID(),
                            null,
                            amount,
                            POLICY,
                            NOW));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> PaymentRequest.openDifference(
                            requestId(),
                            type,
                            groupId(),
                            null,
                            participationId(),
                            memberId(),
                            UUID.randomUUID(),
                            requestId(),
                            amount,
                            POLICY,
                            NOW));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> PaymentRequest.openDifference(
                            requestId(),
                            type,
                            groupId(),
                            postId(),
                            participationId(),
                            memberId(),
                            null,
                            requestId(),
                            amount,
                            POLICY,
                            NOW));
        }
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openDifference(
                        requestId(),
                        GroupType.SUBSCRIPTION,
                        groupId(),
                        postId(),
                        participationId(),
                        memberId(),
                        UUID.randomUUID(),
                        requestId(),
                        amount,
                        POLICY,
                        NOW));
    }

    @Test
    @DisplayName("생성 유형별 칸과 기한을 설정하고 생성 이력을 남긴다")
    void opensWithCorrectShapeAndDeadline() {
        // Given / When
        var delivery = original();
        var purchase = PaymentRequest.openOriginal(
                requestId(),
                GroupType.GROUP_PURCHASE,
                groupId(),
                postId(),
                participationId(),
                memberId(),
                UUID.randomUUID(),
                new Amount(1),
                POLICY,
                NOW);
        var subscription = subscription(participationId());
        var difference = difference(delivery.id());
        // Then
        assertThat(delivery.deadline()).isEqualTo(NOW.plusSeconds(1800));
        assertThat(purchase.deadline()).isEqualTo(NOW.plusSeconds(86400));
        assertThat(subscription.deadline()).isEqualTo(Instant.parse("2027-01-17T15:00:00Z"));
        assertThat(subscription.postId()).isNull();
        assertThat(subscription.sourceEventId()).isNull();
        assertThat(subscription.cycleDate()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(difference.kind()).isEqualTo(PaymentRequestKind.DIFFERENCE);
        assertThat(difference.originalRequestId()).isEqualTo(delivery.id());
        assertThat(difference.deadline()).isEqualTo(delivery.deadline());
        assertThat(delivery.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(delivery.version()).isZero();
        assertThat(subscription.version()).isZero();
        assertThat(difference.version()).isZero();
        assertThat(delivery.histories()).singleElement().satisfies(h -> {
            assertThat(h.eventType()).isEqualTo(PaymentHistoryEvent.REQUEST_OPENED);
            assertThat(h.targetId()).isEqualTo(delivery.id().value());
            assertThat(h.previousState()).isNull();
            assertThat(h.nextState()).isEqualTo("OPEN");
            assertThat(h.occurredAt()).isEqualTo(NOW);
        });
    }

    @Test
    @DisplayName("기한 정각에는 결제 시도를 시작할 수 없다")
    void rejectsAttemptAtDeadline() {
        // Given
        var request = original();
        // When / Then
        assertStateError(() -> request.startAttempt(attemptId(), request.deadline()), PaymentErrorCode.DEADLINE_PASSED);
        assertThat(request.attempts()).isEmpty();
    }

    @Test
    @DisplayName("진행 중 시도나 닫기 요청이나 최종 결과가 있으면 시작을 거절한다")
    void rejectsAttemptWhenUnavailable() {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        // When / Then
        assertStateError(() -> request.startAttempt(attemptId(), NOW), PaymentErrorCode.ATTEMPT_IN_PROGRESS);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        assertStateError(() -> request.startAttempt(attemptId(), NOW), PaymentErrorCode.ATTEMPT_IN_PROGRESS);
        request.requestClose(CloseReason.DISSOLVED, NOW);
        assertStateError(() -> request.startAttempt(attemptId(), NOW), PaymentErrorCode.REQUEST_CLOSING);
        var succeeded = original();
        var successAttempt = succeeded.startAttempt(attemptId(), NOW);
        succeeded.recordAttemptResult(successAttempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
        assertStateError(() -> succeeded.startAttempt(attemptId(), NOW), PaymentErrorCode.REQUEST_FINALIZED);
    }

    @Test
    @DisplayName("기한 뒤 성공도 요청을 성공시키고 중복 결과는 이력을 늘리지 않는다")
    void recordsSuccessIdempotently() {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        var later = request.deadline().plusSeconds(1);
        // When
        assertThat(request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, later))
                .isEqualTo(AttemptOutcome.REQUEST_SUCCEEDED);
        int histories = request.histories().size();
        // Then
        assertThat(request.status()).isEqualTo(PaymentRequestStatus.SUCCEEDED);
        assertThat(request.finalizedAt()).isEqualTo(later);
        assertThat(request.attempts().getFirst().amount()).isEqualTo(request.amount());
        assertThat(request.attempts().getFirst().resolvedAt()).isEqualTo(later);
        assertThat(request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, later.plusSeconds(1)))
                .isEqualTo(AttemptOutcome.ALREADY_RECORDED);
        assertThat(request.histories()).hasSize(histories);
        assertThat(request.finalizedAt()).isEqualTo(later);
    }

    @Test
    @DisplayName("거절 뒤 재시도가 가능하고 모름은 미결제로 확정할 수 있다")
    void retriesAndResolvesUnknown() {
        // Given
        var request = original();
        var first = request.startAttempt(attemptId(), NOW);
        // When
        assertThat(request.recordAttemptResult(first.id(), PaymentAttemptStatus.DECLINED, NOW))
                .isEqualTo(AttemptOutcome.ATTEMPT_RECORDED);
        var second = request.startAttempt(attemptId(), NOW);
        request.recordAttemptResult(second.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        assertThat(request.recordAttemptResult(second.id(), PaymentAttemptStatus.NOT_PAID, NOW))
                .isEqualTo(AttemptOutcome.ATTEMPT_RECORDED);
        // Then
        assertThat(request.attempts())
                .extracting(PaymentAttempt::status)
                .containsExactly(PaymentAttemptStatus.DECLINED, PaymentAttemptStatus.NOT_PAID);
        assertThat(request.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(request.expireIfDue(POLICY, request.deadline())).isEqualTo(ExpiryOutcome.REOPENED);
    }

    @Test
    @DisplayName("허용되지 않는 전이와 없는 시도의 결과를 거절한다")
    void rejectsInvalidTransitions() {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        // When / Then
        assertStateError(
                () -> request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.NOT_PAID, NOW),
                PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        assertStateError(
                () -> request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.DECLINED, NOW),
                PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.NOT_PAID, NOW);
        assertStateError(
                () -> request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW),
                PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        assertStateError(
                () -> request.recordAttemptResult(attemptId(), PaymentAttemptStatus.SUCCEEDED, NOW),
                PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
    }

    @ParameterizedTest
    @EnumSource(CloseReason.class)
    @DisplayName("닫기 요청 중 성공은 닫기 사유로 만료하고 환불 필요를 남긴다")
    void lateSuccessWhileClosing(CloseReason reason) {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        request.requestClose(reason, NOW);
        // When
        var outcome = request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(1));
        // Then
        assertThat(outcome).isEqualTo(AttemptOutcome.LATE_SUCCESS_REFUND_REQUIRED);
        assertThat(request.status()).isEqualTo(PaymentRequestStatus.EXPIRED);
        assertThat(request.expiryReason()).isEqualTo(ExpiryReason.valueOf(reason.name()));
        assertThat(request.isRefundRequired()).isTrue();
    }

    @Test
    @DisplayName("저장된 만료 요청의 모름이 성공으로 확정되어도 최종 결과를 유지한다")
    void lateSuccessAfterExpiry() {
        // Given
        var base = original();
        var attempt = base.startAttempt(attemptId(), NOW);
        base.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        var request = PaymentRequest.reconstitute(
                base.id(),
                base.kind(),
                base.groupType(),
                base.groupId(),
                base.postId(),
                base.participationId(),
                base.memberId(),
                base.sourceEventId(),
                null,
                null,
                base.amount(),
                base.deadline(),
                PaymentRequestStatus.EXPIRED,
                ExpiryReason.SYSTEM,
                null,
                false,
                NOW,
                NOW,
                false,
                0,
                base.attempts());
        // When
        var outcome = request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(5));
        // Then
        assertThat(outcome).isEqualTo(AttemptOutcome.LATE_SUCCESS_REFUND_REQUIRED);
        assertThat(request.status()).isEqualTo(PaymentRequestStatus.EXPIRED);
        assertThat(request.expiryReason()).isEqualTo(ExpiryReason.SYSTEM);
        assertThat(request.finalizedAt()).isEqualTo(NOW);
        assertThat(request.isRefundRequired()).isTrue();
    }

    @Test
    @DisplayName("진행 중 시도가 없으면 즉시 닫고 있으면 거절될 때 닫는다")
    void closesImmediatelyOrAfterAttempt() {
        // Given
        var immediate = original();
        var pending = original();
        var attempt = pending.startAttempt(attemptId(), NOW);
        // When / Then
        assertThat(immediate.requestClose(CloseReason.PARTICIPATION_ENDED, NOW)).isEqualTo(CloseOutcome.EXPIRED);
        assertThat(immediate.expiryReason()).isEqualTo(ExpiryReason.PARTICIPATION_ENDED);
        assertThat(pending.requestClose(CloseReason.DISSOLVED, NOW)).isEqualTo(CloseOutcome.PENDING_ATTEMPT);
        int histories = pending.histories().size();
        assertThat(pending.requestClose(CloseReason.PARTICIPATION_ENDED, NOW))
                .isEqualTo(CloseOutcome.ALREADY_REQUESTED);
        assertThat(pending.histories()).hasSize(histories);
        assertThat(pending.closeReason()).isEqualTo(CloseReason.DISSOLVED);
        assertThat(pending.recordAttemptResult(attempt.id(), PaymentAttemptStatus.DECLINED, NOW))
                .isEqualTo(AttemptOutcome.REQUEST_EXPIRED);
        assertThat(pending.expiryReason()).isEqualTo(ExpiryReason.DISSOLVED);
    }

    @Test
    @DisplayName("기한 전에는 만료하지 않고 모름 시도가 있으면 기한 뒤에도 기다린다")
    void waitsForDeadlineAndUnknown() {
        // Given
        var request = original();
        // When / Then
        assertThat(request.expireIfDue(POLICY, NOW)).isEqualTo(ExpiryOutcome.NOT_DUE);
        var attempt = request.startAttempt(attemptId(), NOW);
        assertThat(request.expireIfDue(POLICY, request.deadline())).isEqualTo(ExpiryOutcome.WAITING_FOR_ATTEMPT);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        assertThat(request.expireIfDue(POLICY, request.deadline())).isEqualTo(ExpiryOutcome.WAITING_FOR_ATTEMPT);
        assertThat(request.isReopened()).isFalse();
    }

    @Test
    @DisplayName("시도가 없거나 거절만 있으면 참여자 미결제로 만료한다")
    void expiresForParticipantNonPayment() {
        // Given
        var empty = original();
        var declined = original();
        var attempt = declined.startAttempt(attemptId(), NOW);
        declined.recordAttemptResult(attempt.id(), PaymentAttemptStatus.DECLINED, NOW);
        // When / Then
        for (var request : List.of(empty, declined)) {
            assertThat(request.expireIfDue(POLICY, request.deadline())).isEqualTo(ExpiryOutcome.EXPIRED);
            assertThat(request.expiryReason()).isEqualTo(ExpiryReason.PARTICIPANT_UNPAID);
        }
    }

    @Test
    @DisplayName("시스템 오류는 한번 재개하고 재개 후 거절만 있어도 시스템 사유로 만료한다")
    void reopensOnlyOnceAndRetainsSystemReason() {
        // Given
        var request = original();
        var first = request.startAttempt(attemptId(), NOW);
        request.recordAttemptResult(first.id(), PaymentAttemptStatus.SYSTEM_ERROR, NOW);
        var due = request.deadline().plusSeconds(30);
        // When
        assertThat(request.expireIfDue(POLICY, due)).isEqualTo(ExpiryOutcome.REOPENED);
        // Then
        assertThat(request.deadline()).isEqualTo(due.plus(POLICY.durationFor(GroupType.DELIVERY)));
        assertThat(request.isReopened()).isTrue();
        assertThat(request.finalizedAt()).isNull();
        var second = request.startAttempt(attemptId(), due);
        request.recordAttemptResult(second.id(), PaymentAttemptStatus.DECLINED, due);
        assertThat(request.expireIfDue(POLICY, request.deadline())).isEqualTo(ExpiryOutcome.EXPIRED);
        assertThat(request.expiryReason()).isEqualTo(ExpiryReason.SYSTEM);
    }

    @Test
    @DisplayName("최종 결과 이후 닫기와 만료는 상태와 이력을 바꾸지 않는다")
    void finalResultIsStable() {
        // Given
        var request = original();
        request.expireIfDue(POLICY, request.deadline());
        var finalizedAt = request.finalizedAt();
        int histories = request.histories().size();
        // When / Then
        assertThat(request.expireIfDue(POLICY, request.deadline().plusSeconds(1)))
                .isEqualTo(ExpiryOutcome.NOT_DUE);
        assertThat(request.requestClose(CloseReason.DISSOLVED, NOW)).isEqualTo(CloseOutcome.ALREADY_FINAL);
        assertThat(request.finalizedAt()).isEqualTo(finalizedAt);
        assertThat(request.expiryReason()).isEqualTo(ExpiryReason.PARTICIPANT_UNPAID);
        assertThat(request.histories()).hasSize(histories);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> request.attempts().clear());
    }

    @ParameterizedTest
    @EnumSource(PaymentAttemptStatus.class)
    @DisplayName("모든 시도 상태 조합에서 허용된 전이와 동일 결과의 멱등성만 허용한다")
    void enforcesEveryAttemptTransition(PaymentAttemptStatus previous) {
        // Given
        for (var result : PaymentAttemptStatus.values()) {
            var base = original();
            var id = attemptId();
            var request = PaymentRequest.reconstitute(
                    base.id(),
                    base.kind(),
                    base.groupType(),
                    base.groupId(),
                    base.postId(),
                    base.participationId(),
                    base.memberId(),
                    base.sourceEventId(),
                    null,
                    null,
                    base.amount(),
                    base.deadline(),
                    PaymentRequestStatus.OPEN,
                    null,
                    null,
                    false,
                    NOW,
                    null,
                    false,
                    0,
                    List.of(PaymentAttempt.reconstitute(id, base.amount(), previous, NOW, null)));
            boolean allowed = previous == PaymentAttemptStatus.REQUESTED
                            && List.of(
                                            PaymentAttemptStatus.SUCCEEDED,
                                            PaymentAttemptStatus.DECLINED,
                                            PaymentAttemptStatus.SYSTEM_ERROR,
                                            PaymentAttemptStatus.UNKNOWN)
                                    .contains(result)
                    || previous == PaymentAttemptStatus.UNKNOWN
                            && List.of(PaymentAttemptStatus.SUCCEEDED, PaymentAttemptStatus.NOT_PAID)
                                    .contains(result);
            // When / Then
            if (previous == result) {
                assertThat(request.recordAttemptResult(id, result, NOW)).isEqualTo(AttemptOutcome.ALREADY_RECORDED);
                assertThat(request.histories()).isEmpty();
            } else if (allowed) {
                request.recordAttemptResult(id, result, NOW);
                assertThat(request.attempts().getFirst().status()).isEqualTo(result);
            } else {
                assertStateError(
                        () -> request.recordAttemptResult(id, result, NOW),
                        PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
                assertThat(request.attempts().getFirst().status()).isEqualTo(previous);
                assertThat(request.histories()).isEmpty();
            }
        }
    }

    @Test
    @DisplayName("시스템 오류 후 추가 시도가 없어도 두 번째 기한에는 시스템 사유로 만료한다")
    void expiresAfterReopenWithoutRetry() {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SYSTEM_ERROR, NOW);
        // When
        request.expireIfDue(POLICY, request.deadline());
        var outcome = request.expireIfDue(POLICY, request.deadline());
        // Then
        assertThat(outcome).isEqualTo(ExpiryOutcome.EXPIRED);
        assertThat(request.expiryReason()).isEqualTo(ExpiryReason.SYSTEM);
    }

    @Test
    @DisplayName("이력은 시도 생성과 상태 전이와 닫기와 요청 만료마다 한 개씩 남긴다")
    void appendsHistoryForEachChange() {
        // Given
        var request = original();
        request.clearHistories(Set.of(request.histories().getFirst().id()));
        var id = attemptId();
        // When
        request.startAttempt(id, NOW);
        request.requestClose(CloseReason.DISSOLVED, NOW.plusSeconds(1));
        request.recordAttemptResult(id, PaymentAttemptStatus.UNKNOWN, NOW.plusSeconds(2));
        request.recordAttemptResult(id, PaymentAttemptStatus.NOT_PAID, NOW.plusSeconds(3));
        // Then
        assertThat(request.histories())
                .extracting(PaymentHistory::eventType)
                .containsExactly(
                        PaymentHistoryEvent.ATTEMPT_STARTED,
                        PaymentHistoryEvent.CLOSE_REQUESTED,
                        PaymentHistoryEvent.ATTEMPT_RESULT_RECORDED,
                        PaymentHistoryEvent.ATTEMPT_RESULT_RECORDED,
                        PaymentHistoryEvent.REQUEST_FINALIZED);
        assertThat(request.histories()).extracting(PaymentHistory::id).doesNotHaveDuplicates();
        assertThat(request.histories().get(2)).satisfies(h -> {
            assertThat(h.targetType()).isEqualTo(PaymentHistoryTarget.ATTEMPT);
            assertThat(h.targetId()).isEqualTo(id.value());
            assertThat(h.previousState()).isEqualTo("REQUESTED");
            assertThat(h.nextState()).isEqualTo("UNKNOWN");
            assertThat(h.reason()).isNull();
            assertThat(h.occurredAt()).isEqualTo(NOW.plusSeconds(2));
        });
        assertThat(request.histories().getLast()).satisfies(h -> {
            assertThat(h.previousState()).isEqualTo("OPEN");
            assertThat(h.nextState()).isEqualTo("EXPIRED");
            assertThat(h.reason()).isEqualTo("DISSOLVED");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "groupId", "participationId", "memberId", "amount", "policy", "now"})
    @DisplayName("모든 생성 경로는 공통 필수 칸의 누락을 거절한다")
    void rejectsMissingCommonFields(String missing) {
        // Given
        var id = missing.equals("id") ? null : requestId();
        var group = missing.equals("groupId") ? null : groupId();
        var participation = missing.equals("participationId") ? null : participationId();
        var member = missing.equals("memberId") ? null : memberId();
        var amount = missing.equals("amount") ? null : new Amount(1000);
        var policy = missing.equals("policy") ? null : POLICY;
        var now = missing.equals("now") ? null : NOW;
        // When / Then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openOriginal(
                        id,
                        GroupType.DELIVERY,
                        group,
                        postId(),
                        participation,
                        member,
                        UUID.randomUUID(),
                        amount,
                        policy,
                        now));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openSubscription(
                        id, group, participation, member, LocalDate.of(2027, 1, 15), amount, policy, now));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PaymentRequest.openDifference(
                        id,
                        GroupType.GROUP_PURCHASE,
                        group,
                        postId(),
                        participation,
                        member,
                        UUID.randomUUID(),
                        requestId(),
                        amount,
                        policy,
                        now));
    }

    @Test
    @DisplayName("저장한 이력 식별자만 지우고 그 뒤 생긴 성공 이력은 유지한다")
    void clearsOnlyPersistedHistoryIds() {
        // Given
        var request = original();
        var attempt = request.startAttempt(attemptId(), NOW);
        var persistedIds = Set.of(
                request.histories().getFirst().id(),
                request.histories().getLast().id());
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(1));
        // When
        request.clearHistories(persistedIds);
        request.clearHistories(persistedIds);
        // Then
        assertThat(request.histories())
                .extracting(PaymentHistory::eventType)
                .containsExactly(PaymentHistoryEvent.ATTEMPT_RESULT_RECORDED, PaymentHistoryEvent.REQUEST_FINALIZED);
    }

    private static void assertStateError(Runnable action, PaymentErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        PaymentStateException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(code));
    }
}
