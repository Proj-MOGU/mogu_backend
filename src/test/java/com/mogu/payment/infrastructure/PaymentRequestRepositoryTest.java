package com.mogu.payment.infrastructure;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.payment.domain.AttemptOutcome;
import com.mogu.payment.domain.CloseReason;
import com.mogu.payment.domain.ExpiryOutcome;
import com.mogu.payment.domain.PaymentAttempt;
import com.mogu.payment.domain.PaymentAttemptStatus;
import com.mogu.payment.domain.PaymentErrorCode;
import com.mogu.payment.domain.PaymentHistory;
import com.mogu.payment.domain.PaymentHistoryEvent;
import com.mogu.payment.domain.PaymentRequest;
import com.mogu.payment.domain.PaymentRequestId;
import com.mogu.payment.domain.PaymentRequestRepository;
import com.mogu.payment.domain.PaymentRequestStatus;
import com.mogu.payment.domain.PaymentStateException;
import jakarta.persistence.EntityManager;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;

class PaymentRequestRepositoryTest extends PaymentRepositoryIntegrationTest {
    @Autowired
    PaymentRequestRepositoryTest(
            EntityManager entityManager, PlatformTransactionManager manager, PaymentRequestRepository requests) {
        super(entityManager, manager, requests);
    }

    @Test
    @DisplayName("생성한 요청과 시도를 조회하면 모든 값이 저장 정밀도로 복원된다")
    void createsAndLoadsRequest() {
        // Given
        var request = original();
        // When
        assertThat(transaction.<Boolean>execute(status -> requests.create(request)))
                .isTrue();
        request.startAttempt(attemptId(), NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        var loaded = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        // Then
        var expected = new PaymentRequestMapper().toDomain(new PaymentRequestMapper().toJpaEntity(request));
        assertThat(loaded)
                .usingRecursiveComparison()
                .ignoringFields("histories")
                .isEqualTo(expected);
        assertThat(loaded.createdAt()).isEqualTo(NOW.truncatedTo(ChronoUnit.MICROS));
        assertThat(request.histories()).isEmpty();
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id IN ('" + request.id() + "', '"
                        + request.attempts().getFirst().id() + "')"))
                .isEqualTo(2);
        assertThat(transaction.<PaymentRequestId>execute(status -> requests.findBySourceEventId(request.sourceEventId())
                        .orElseThrow()
                        .id()))
                .isEqualTo(request.id());
    }

    @Test
    @DisplayName("같은 사건으로 생성하면 두 번째 요청과 이력은 넣지 않는다")
    void deduplicatesSourceEvent() {
        // Given
        var source = UUID.randomUUID();
        var first = original(source);
        var second = original(source);
        // When / Then
        assertThat(transaction.<Boolean>execute(status -> requests.create(first)))
                .isTrue();
        assertThat(transaction.<Boolean>execute(status -> requests.create(second)))
                .isFalse();
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE source_event_id = '" + source + "'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '" + second.id() + "'"))
                .isZero();
        assertThat(second.histories()).hasSize(1);
    }

    @Test
    @DisplayName("같은 참여와 주기 날짜의 구독은 중복 생성하지 않는다")
    void deduplicatesSubscription() {
        // Given
        var participation = participationId();
        var first = subscription(participation);
        var second = subscription(participation);
        // When / Then
        assertThat(transaction.<Boolean>execute(status -> requests.create(first)))
                .isTrue();
        assertThat(transaction.<Boolean>execute(status -> requests.create(second)))
                .isFalse();
        assertThat(transaction.<PaymentRequestId>execute(
                        status -> requests.findSubscription(participation, first.cycleDate())
                                .orElseThrow()
                                .id()))
                .isEqualTo(first.id());
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE participation_id = '" + participation + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("원래 결제 하나에 차액 요청은 한 번만 생성한다")
    void deduplicatesDifference() {
        // Given
        var original = original();
        transaction.executeWithoutResult(status -> requests.create(original));
        var first = difference(original.id());
        var second = difference(original.id());
        // When / Then
        assertThat(transaction.<Boolean>execute(status -> requests.create(first)))
                .isTrue();
        assertThat(transaction.<Boolean>execute(status -> requests.create(second)))
                .isFalse();
        assertThat(count(
                        "SELECT count(*) FROM pay_payment_request WHERE original_request_id = '" + original.id() + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("서로 다른 트랜잭션의 두 성공 시도는 데이터베이스가 거절한다")
    void rejectsTwoSuccessfulAttempts() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var first = request.startAttempt(attemptId(), NOW);
        request.recordAttemptResult(first.id(), PaymentAttemptStatus.DECLINED, NOW.plusSeconds(1));
        transaction.executeWithoutResult(status -> requests.update(request));
        request.startAttempt(attemptId(), NOW.plusSeconds(2));
        transaction.executeWithoutResult(status -> requests.update(request));
        // When
        Throwable failure = catchThrowable(() -> transaction.executeWithoutResult(status -> {
            // Isolate the UNIQUE index from the transition guard; all DDL and DML are rolled back.
            status.setRollbackOnly();
            entityManager
                    .createNativeQuery("ALTER TABLE pay_payment_attempt DISABLE TRIGGER pay_attempt_protected")
                    .executeUpdate();
            entityManager
                    .createNativeQuery(
                            "UPDATE pay_payment_attempt SET status = 'SUCCEEDED', resolved_at = CURRENT_TIMESTAMP"
                                    + " WHERE request_id = :id")
                    .setParameter("id", request.id().value())
                    .executeUpdate();
        }));
        // Then
        var violation = findCause(failure, org.hibernate.exception.ConstraintViolationException.class);
        assertThat(violation.getSQLState()).isEqualTo("23505");
        assertThat(violation.getConstraintName()).isEqualTo("pay_attempt_succeeded_unique");
        assertThat(count("SELECT count(*) FROM pay_payment_attempt WHERE request_id = '" + request.id()
                        + "' AND status = 'SUCCEEDED'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM pg_trigger WHERE tgrelid = 'pay_payment_attempt'::regclass AND"
                        + " tgname = 'pay_attempt_protected' AND tgenabled = 'O'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("요청됨과 모름을 포함해 두 진행 중 시도는 데이터베이스가 거절한다")
    void rejectsTwoActiveAttempts() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        insertAttempt(request.id(), "REQUESTED");
        execute("UPDATE pay_payment_attempt SET status = 'UNKNOWN' WHERE request_id = '" + request.id() + "'");
        // When / Then
        assertThatThrownBy(() -> insertAttempt(request.id(), "REQUESTED"))
                .hasStackTraceContaining("pay_attempt_in_progress_unique");
    }

    @Test
    @DisplayName("네이티브 SQL로 요청과 시도의 금액 영을 저장해도 체크 제약이 거절한다")
    void rejectsZeroAmount() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When / Then
        assertThatThrownBy(() -> execute("""
            INSERT INTO pay_payment_request
                (id, kind, group_type, group_id, post_id, participation_id, member_id, source_event_id,
                 amount, deadline, status, reopened, created_at, refund_required, version)
            SELECT gen_random_uuid(), kind, group_type, group_id, post_id, participation_id, member_id, gen_random_uuid(),
                   0, deadline, status, reopened, created_at, refund_required, version
            FROM pay_payment_request WHERE id = '\
            """ + request.id() + "'"))
                .hasStackTraceContaining("pay_payment_request_amount_check");
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    // Isolate the amount CHECK from the parent's amount matching guard, then roll back.
                    status.setRollbackOnly();
                    entityManager
                            .createNativeQuery(
                                    "ALTER TABLE pay_payment_attempt DISABLE TRIGGER pay_attempt_insert_validated")
                            .executeUpdate();
                    entityManager
                            .createNativeQuery(
                                    "INSERT INTO pay_payment_attempt (id, request_id, amount, status, created_at)"
                                            + " VALUES (:id, :requestId, 0, 'REQUESTED', CURRENT_TIMESTAMP)")
                            .setParameter("id", UUID.randomUUID())
                            .setParameter("requestId", request.id().value())
                            .executeUpdate();
                }))
                .hasStackTraceContaining("pay_payment_attempt_amount_check");
        assertThat(count("SELECT count(*) FROM pg_trigger WHERE tgrelid = 'pay_payment_attempt'::regclass AND"
                        + " tgname = 'pay_attempt_insert_validated' AND tgenabled = 'O'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("이력은 수정과 삭제를 트리거로 거절한다")
    void historyIsAppendOnly() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When / Then
        assertThatThrownBy(() -> execute("UPDATE pay_payment_history SET next_state = 'EXPIRED' WHERE target_id = '"
                        + request.id() + "'"))
                .hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> execute("DELETE FROM pay_payment_history WHERE target_id = '" + request.id() + "'"))
                .hasStackTraceContaining("append-only");
    }

    @Test
    @DisplayName("상태 변경 저장은 새 시도와 이력을 저장하고 중복 이력을 남기지 않는다")
    void updatesRequestAttemptsAndHistory() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When
        transaction.executeWithoutResult(status -> {
            var loaded = requests.findByIdForUpdate(request.id()).orElseThrow();
            var first = loaded.startAttempt(attemptId(), NOW);
            requests.update(loaded);
            loaded.recordAttemptResult(first.id(), PaymentAttemptStatus.DECLINED, NOW.plusSeconds(1));
            var retry = loaded.startAttempt(attemptId(), NOW.plusSeconds(2));
            requests.update(loaded);
            loaded.recordAttemptResult(retry.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(3));
            requests.update(loaded);
            requests.update(loaded);
            assertThat(loaded.histories()).hasSize(5);
        });
        // Then
        var loaded = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(loaded.status()).isEqualTo(PaymentRequestStatus.SUCCEEDED);
        assertThat(loaded.version()).isEqualTo(4);
        assertThat(loaded.finalizedAt()).isEqualTo(NOW.plusSeconds(3).truncatedTo(ChronoUnit.MICROS));
        assertThat(loaded.attempts())
                .extracting(PaymentAttempt::status)
                .containsExactly(PaymentAttemptStatus.DECLINED, PaymentAttemptStatus.SUCCEEDED);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '" + request.id()
                        + "' OR target_id IN " + "(SELECT id FROM pay_payment_attempt WHERE request_id = '"
                        + request.id() + "')"))
                .isEqualTo(6);
    }

    @Test
    @DisplayName("동시에 잠그고 시도를 시작하면 한 트랜잭션만 성공한다")
    void serializesConcurrentAttemptStarts() throws Exception {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var locked = new CountDownLatch(1);
        var competitorStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            // When
            var first = executor.submit(() -> transaction.execute(status -> {
                var loaded = requests.findByIdForUpdate(request.id()).orElseThrow();
                locked.countDown();
                await(competitorStarted);
                loaded.startAttempt(attemptId(), NOW);
                requests.update(loaded);
                return true;
            }));
            var second = executor.submit(() -> {
                await(locked);
                return catchThrowable(() -> transaction.executeWithoutResult(status -> {
                    competitorStarted.countDown();
                    var loaded = requests.findByIdForUpdate(request.id()).orElseThrow();
                    loaded.startAttempt(attemptId(), NOW);
                    requests.update(loaded);
                }));
            });
            // Then
            assertThat(first.get(15, TimeUnit.SECONDS)).isTrue();
            assertThat(second.get(15, TimeUnit.SECONDS))
                    .isInstanceOfSatisfying(
                            PaymentStateException.class,
                            e -> assertThat(e.errorCode()).isEqualTo(PaymentErrorCode.ATTEMPT_IN_PROGRESS));
        }
        assertThat(count("SELECT count(*) FROM pay_payment_attempt WHERE request_id = '" + request.id() + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("먼저 조회한 엔티티와 시도 목록도 잠금 뒤 최신 상태로 새로 읽는다")
    void refreshesPreviouslyLoadedAggregate() throws Exception {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var attempt = request.startAttempt(attemptId(), NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        try (var executor = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                var previous =
                        requests.findBySourceEventId(request.sourceEventId()).orElseThrow();
                assertThat(previous.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.REQUESTED);
                // When
                try {
                    executor.submit(() -> transaction.executeWithoutResult(other -> {
                                var changed =
                                        requests.findByIdForUpdate(request.id()).orElseThrow();
                                changed.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
                                changed.requestClose(CloseReason.DISSOLVED, NOW);
                                requests.update(changed);
                            }))
                            .get(15, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                var refreshed = requests.findByIdForUpdate(request.id()).orElseThrow();
                // Then
                assertThat(refreshed.closeReason()).isEqualTo(CloseReason.DISSOLVED);
                assertThat(refreshed.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.UNKNOWN);
                assertThatThrownBy(() -> refreshed.startAttempt(attemptId(), NOW))
                        .isInstanceOf(PaymentStateException.class);
            });
        }
    }

    @Test
    @DisplayName("오래된 일반 조회 객체는 다른 트랜잭션의 만료와 환불 표시를 덮어쓸 수 없다")
    void rejectsStaleUpdateAfterLateSuccess() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var attempt = request.startAttempt(attemptId(), NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        try (var executor = Executors.newSingleThreadExecutor()) {
            // When / Then
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                        var stale = requests.findBySourceEventId(request.sourceEventId())
                                .orElseThrow();
                        assertThat(stale.status()).isEqualTo(PaymentRequestStatus.OPEN);
                        assertThat(stale.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.REQUESTED);
                        try {
                            executor.submit(() -> transaction.executeWithoutResult(other -> {
                                        var current = requests.findByIdForUpdate(request.id())
                                                .orElseThrow();
                                        current.requestClose(CloseReason.DISSOLVED, NOW.plusSeconds(1));
                                        current.recordAttemptResult(
                                                attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(2));
                                        requests.update(current);
                                    }))
                                    .get(15, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            throw new AssertionError(e);
                        }
                        stale.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(3));
                        requests.update(stale);
                    }))
                    .isInstanceOf(OptimisticLockingFailureException.class);
        }
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.EXPIRED);
        assertThat(actual.isRefundRequired()).isTrue();
        assertThat(actual.closeReason()).isEqualTo(CloseReason.DISSOLVED);
        assertThat(actual.version()).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '" + request.id()
                        + "' OR target_id = '" + attempt.id() + "'"))
                .isEqualTo(5);
    }

    @Test
    @DisplayName("같은 트랜잭션의 같은 객체를 두 번 저장하면 버전이 두 번 증가한다")
    void incrementsVersionForEveryUpdate() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        assertThat(request.version()).isZero();
        // When
        PaymentRequest updated = transaction.execute(status -> {
            var current = requests.findByIdForUpdate(request.id()).orElseThrow();
            var attempt = current.startAttempt(attemptId(), NOW);
            requests.update(current);
            assertThat(current.version()).isEqualTo(1);
            current.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW.plusSeconds(1));
            requests.update(current);
            assertThat(current.version()).isEqualTo(2);
            assertThat(current.histories()).hasSize(2);
            return current;
        });
        // Then
        assertThat(updated.histories()).isEmpty();
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.version()).isEqualTo(2);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.UNKNOWN);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("같은 트랜잭션의 일반 재조회는 새 모름 시도와 최신 버전을 보며 만료를 기다린다")
    void keepsCachedAttemptsAndVersionInSync(boolean subscription) {
        // Given
        var request = subscription ? subscription(participationId()) : original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When
        transaction.executeWithoutResult(status -> {
            var current = requests.findByIdForUpdate(request.id()).orElseThrow();
            var attempt = current.startAttempt(attemptId(), NOW);
            current.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW.plusSeconds(1));
            requests.update(current);
            var reloaded = subscription
                    ? requests.findSubscription(request.participationId(), request.cycleDate())
                            .orElseThrow()
                    : requests.findBySourceEventId(request.sourceEventId()).orElseThrow();
            // Then
            assertThat(reloaded.version()).isEqualTo(1);
            assertThat(reloaded.version()).isEqualTo(current.version());
            assertThat(reloaded.attempts())
                    .singleElement()
                    .satisfies(a -> assertThat(a.status()).isEqualTo(PaymentAttemptStatus.UNKNOWN));
            assertThat(reloaded.expireIfDue(POLICY, reloaded.deadline())).isEqualTo(ExpiryOutcome.WAITING_FOR_ATTEMPT);
            requests.update(reloaded);
            assertThat(reloaded.version()).isEqualTo(2);
        });
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(actual.version()).isEqualTo(2);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.UNKNOWN);
    }

    @Test
    @DisplayName("요청의 불변 칸과 최종 결과와 환불과 닫기 이유는 네이티브 변경도 거절한다")
    void protectsRequestsFromNativeMutations() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var attempt = request.startAttempt(attemptId(), NOW);
        request.requestClose(CloseReason.DISSOLVED, NOW);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        String where = " WHERE id = '" + request.id() + "'";
        // When / Then
        for (String change : List.of(
                "status = 'SUCCEEDED'",
                "expiry_reason = 'SYSTEM'",
                "finalized_at = finalized_at + INTERVAL '1 second'")) {
            assertThatThrownBy(() -> execute("UPDATE pay_payment_request SET " + change + where))
                    .hasStackTraceContaining("final result cannot change");
        }
        assertThatThrownBy(() -> execute("UPDATE pay_payment_request SET refund_required = false" + where))
                .hasStackTraceContaining("refund_required cannot be cleared");
        assertThatThrownBy(() -> execute("UPDATE pay_payment_request SET close_reason = 'PARTICIPATION_ENDED'" + where))
                .hasStackTraceContaining("close_reason cannot change");
        for (String change : List.of(
                "id = gen_random_uuid()",
                "kind = 'DIFFERENCE'",
                "group_type = 'GROUP_PURCHASE'",
                "group_id = gen_random_uuid()",
                "post_id = NULL",
                "participation_id = gen_random_uuid()",
                "member_id = gen_random_uuid()",
                "source_event_id = NULL",
                "cycle_date = CURRENT_DATE",
                "original_request_id = gen_random_uuid()",
                "amount = amount + 1",
                "created_at = created_at + INTERVAL '1 second'")) {
            assertThatThrownBy(() -> execute("UPDATE pay_payment_request SET " + change + where))
                    .hasStackTraceContaining("immutable fields cannot change");
        }
        assertThatThrownBy(() -> execute("DELETE FROM pay_payment_request" + where))
                .hasStackTraceContaining("DELETE is forbidden");
    }

    @Test
    @DisplayName("재개 표시와 시도의 불변 칸과 최종 상태는 네이티브 변경도 거절한다")
    void protectsReopenAndAttemptTransitions() {
        // Given
        var reopened = original();
        transaction.executeWithoutResult(status -> requests.create(reopened));
        var failed = reopened.startAttempt(attemptId(), NOW);
        reopened.recordAttemptResult(failed.id(), PaymentAttemptStatus.SYSTEM_ERROR, NOW);
        reopened.expireIfDue(POLICY, reopened.deadline());
        transaction.executeWithoutResult(status -> requests.update(reopened));
        var succeeded = original();
        transaction.executeWithoutResult(status -> requests.create(succeeded));
        var success = succeeded.startAttempt(attemptId(), NOW);
        succeeded.recordAttemptResult(success.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
        transaction.executeWithoutResult(status -> requests.update(succeeded));
        String where = " WHERE id = '" + success.id() + "'";
        // When / Then
        assertThatThrownBy(() ->
                        execute("UPDATE pay_payment_request SET reopened = false WHERE id = '" + reopened.id() + "'"))
                .hasStackTraceContaining("reopened cannot be cleared");
        assertThatThrownBy(() -> execute("DELETE FROM pay_payment_attempt" + where))
                .hasStackTraceContaining("DELETE is forbidden");
        assertThatThrownBy(() -> execute("UPDATE pay_payment_attempt SET status = 'DECLINED'" + where))
                .hasStackTraceContaining("invalid status transition");
        for (String change : List.of(
                "id = gen_random_uuid()",
                "request_id = gen_random_uuid()",
                "amount = amount + 1",
                "created_at = created_at + INTERVAL '1 second'")) {
            assertThatThrownBy(() -> execute("UPDATE pay_payment_attempt SET " + change + where))
                    .hasStackTraceContaining("immutable fields cannot change");
        }
        execute("UPDATE pay_payment_attempt SET status = status" + where);
    }

    @Test
    @DisplayName("생성 트랜잭션이 롤백되어도 같은 객체로 다시 생성하면 생성 이력도 남긴다")
    void retainsHistoryAfterCreateRollback() {
        // Given
        var request = original();
        var historyId = request.histories().getFirst().id();
        // When
        transaction.executeWithoutResult(status -> {
            assertThat(requests.create(request)).isTrue();
            assertThat(request.histories()).hasSize(1);
            status.setRollbackOnly();
        });
        // Then
        assertThat(request.histories()).extracting(h -> h.id()).containsExactly(historyId);
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE id = '" + request.id() + "'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE id = '" + historyId + "'"))
                .isZero();
        assertThat(transaction.<Boolean>execute(status -> requests.create(request)))
                .isTrue();
        assertThat(request.histories()).isEmpty();
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE id = '" + request.id() + "'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE id = '" + historyId + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("저장 뒤 생긴 성공 이력은 첫 커밋에서 유지되고 다음 저장과 커밋에서 기록된다")
    void retainsHistoryAddedAfterLastUpdate() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When
        transaction.executeWithoutResult(status -> {
            var attempt = request.startAttempt(attemptId(), NOW);
            requests.update(request);
            request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(1));
        });
        // Then
        assertThat(request.histories())
                .extracting(PaymentHistory::eventType)
                .containsExactly(PaymentHistoryEvent.ATTEMPT_RESULT_RECORDED, PaymentHistoryEvent.REQUEST_FINALIZED);
        var beforeSecondSave = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(beforeSecondSave.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(beforeSecondSave.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.REQUESTED);
        transaction.executeWithoutResult(status -> requests.update(request));
        assertThat(request.histories()).isEmpty();
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.SUCCEEDED);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.SUCCEEDED);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '" + request.id()
                        + "' AND event_type = 'REQUEST_FINALIZED'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '"
                        + request.attempts().getFirst().id() + "' AND event_type = 'ATTEMPT_RESULT_RECORDED'"))
                .isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentAttemptStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "REQUESTED")
    @DisplayName("새 시도는 요청됨 상태 이외의 상태로 삽입할 수 없다")
    void rejectsResolvedAttemptInsert(PaymentAttemptStatus status) {
        // Given
        var request = original();
        transaction.executeWithoutResult(tx -> requests.create(request));
        // When / Then
        assertThatThrownBy(() -> insertAttempt(request.id(), status.name()))
                .hasStackTraceContaining("must start as REQUESTED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLOSING", "EXPIRED", "SUCCEEDED"})
    @DisplayName("닫기 요청 중이거나 이미 확정된 요청에는 새 시도를 삽입할 수 없다")
    void rejectsAttemptInsertIntoUnavailableRequest(String state) {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        if (state.equals("EXPIRED")) {
            request.requestClose(CloseReason.DISSOLVED, NOW);
        } else {
            var attempt = request.startAttempt(attemptId(), NOW);
            if (state.equals("CLOSING")) request.requestClose(CloseReason.DISSOLVED, NOW);
            else request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
        }
        transaction.executeWithoutResult(status -> requests.update(request));
        // When / Then
        assertThatThrownBy(() -> insertAttempt(request.id(), "REQUESTED"))
                .hasStackTraceContaining("requires an OPEN request without close_reason");
        if (state.equals("EXPIRED")) {
            assertThat(request.isRefundRequired()).isFalse();
            assertThatThrownBy(() -> insertAttempt(request.id(), "SUCCEEDED"))
                    .hasStackTraceContaining("must start as REQUESTED");
        }
    }

    @Test
    @DisplayName("성공 시도 없이 요청만 성공으로 바꾸면 지연 제약 검사가 거절한다")
    void rejectsRequestSuccessWithoutSuccessfulAttempt() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    entityManager
                            .createNativeQuery("UPDATE pay_payment_request SET status = 'SUCCEEDED', finalized_at ="
                                    + " CURRENT_TIMESTAMP WHERE id = :id")
                            .setParameter("id", request.id().value())
                            .executeUpdate();
                    entityManager
                            .createNativeQuery("SET CONSTRAINTS ALL IMMEDIATE")
                            .executeUpdate();
                }))
                .hasStackTraceContaining("SUCCEEDED requires exactly one successful attempt");
        assertThat(transaction.<PaymentRequestStatus>execute(status ->
                        requests.findByIdForUpdate(request.id()).orElseThrow().status()))
                .isEqualTo(PaymentRequestStatus.OPEN);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("성공 시도와 열린 요청 또는 환불 표시 없는 만료 요청의 조합은 커밋을 거절한다")
    void rejectsUnmatchedSuccessfulAttemptAtCommit(boolean expired) {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        insertAttempt(request.id(), "REQUESTED");
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    if (expired) {
                        entityManager
                                .createNativeQuery(
                                        "UPDATE pay_payment_request SET status = 'EXPIRED', expiry_reason = 'SYSTEM',"
                                                + " finalized_at = CURRENT_TIMESTAMP WHERE id = :id")
                                .setParameter("id", request.id().value())
                                .executeUpdate();
                    }
                    entityManager
                            .createNativeQuery("UPDATE pay_payment_attempt SET status = 'SUCCEEDED', resolved_at ="
                                    + " CURRENT_TIMESTAMP WHERE request_id = :id")
                            .setParameter("id", request.id().value())
                            .executeUpdate();
                }))
                .hasStackTraceContaining("success requires SUCCEEDED or EXPIRED with refund_required");
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.REQUESTED);
    }

    @Test
    @DisplayName("만료 후 모름 시도의 늦은 성공은 환불 표시와 함께 저장하면 커밋할 수 있다")
    void commitsLateSuccessWithRefundAfterExpiry() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var attempt = request.startAttempt(attemptId(), NOW);
        request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        execute("UPDATE pay_payment_request SET status = 'EXPIRED', expiry_reason = 'SYSTEM', finalized_at ="
                + " CURRENT_TIMESTAMP WHERE id = '"
                + request.id() + "'");
        // When
        transaction.executeWithoutResult(status -> {
            var expired = requests.findByIdForUpdate(request.id()).orElseThrow();
            assertThat(expired.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW.plusSeconds(1)))
                    .isEqualTo(AttemptOutcome.LATE_SUCCESS_REFUND_REQUIRED);
            requests.update(expired);
        });
        // Then
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.EXPIRED);
        assertThat(actual.isRefundRequired()).isTrue();
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.SUCCEEDED);
    }

    @Test
    @DisplayName("저장 전의 여러 재시도와 모름에서 미결제로의 전이를 순서대로 저장한다")
    void persistsUnsavedRetriesAndUnknownResolution() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var first = request.startAttempt(attemptId(), NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        request.recordAttemptResult(first.id(), PaymentAttemptStatus.UNKNOWN, NOW);
        request.recordAttemptResult(first.id(), PaymentAttemptStatus.NOT_PAID, NOW);
        var second = request.startAttempt(attemptId(), NOW.plusSeconds(1));
        request.recordAttemptResult(second.id(), PaymentAttemptStatus.DECLINED, NOW.plusSeconds(2));
        var third = request.startAttempt(attemptId(), NOW.plusSeconds(3));
        request.recordAttemptResult(third.id(), PaymentAttemptStatus.UNKNOWN, NOW.plusSeconds(4));
        request.recordAttemptResult(third.id(), PaymentAttemptStatus.NOT_PAID, NOW.plusSeconds(5));
        // When
        transaction.executeWithoutResult(status -> requests.update(request));
        // Then
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(actual.attempts())
                .extracting(PaymentAttempt::status)
                .containsExactly(
                        PaymentAttemptStatus.NOT_PAID, PaymentAttemptStatus.DECLINED, PaymentAttemptStatus.NOT_PAID);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("요청과 시도의 성공 저장 순서가 달라도 최종 정합성이 맞으면 커밋한다")
    void validatesFinalSuccessRegardlessOfWriteOrder(boolean requestFirst) {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        insertAttempt(request.id(), "REQUESTED");
        // When
        transaction.executeWithoutResult(status -> {
            Runnable updateRequest = () -> entityManager
                    .createNativeQuery(
                            "UPDATE pay_payment_request SET status = 'SUCCEEDED', finalized_at = CURRENT_TIMESTAMP"
                                    + " WHERE id = :id")
                    .setParameter("id", request.id().value())
                    .executeUpdate();
            Runnable updateAttempt = () -> entityManager
                    .createNativeQuery(
                            "UPDATE pay_payment_attempt SET status = 'SUCCEEDED', resolved_at = CURRENT_TIMESTAMP"
                                    + " WHERE request_id = :id")
                    .setParameter("id", request.id().value())
                    .executeUpdate();
            if (requestFirst) {
                updateRequest.run();
                updateAttempt.run();
            } else {
                updateAttempt.run();
                updateRequest.run();
            }
            entityManager.createNativeQuery("SET CONSTRAINTS ALL IMMEDIATE").executeUpdate();
        });
        // Then
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.SUCCEEDED);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.SUCCEEDED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUCCEEDED", "CLOSED", "CLOSING"})
    @DisplayName("성공하거나 닫은 요청을 생성하려 하면 입력 예외를 내고 어떤 행도 저장하지 않는다")
    void rejectsCreateAfterSuccessOrClose(String state) {
        // Given
        var request = original();
        if (state.equals("SUCCEEDED")) {
            var attempt = request.startAttempt(attemptId(), NOW);
            request.recordAttemptResult(attempt.id(), PaymentAttemptStatus.SUCCEEDED, NOW);
        } else {
            if (state.equals("CLOSING")) request.startAttempt(attemptId(), NOW);
            request.requestClose(CloseReason.DISSOLVED, NOW);
        }
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> requests.create(request)))
                .isInstanceOf(InvalidDataAccessApiUsageException.class)
                .hasCauseInstanceOf(IllegalArgumentException.class)
                .satisfies(exception -> assertThat(exception.getCause())
                        .hasMessage("create accepts only a newly opened payment request"));
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE id = '" + request.id() + "'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM pay_payment_attempt WHERE request_id = '" + request.id() + "'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM pay_payment_history WHERE target_id = '" + request.id() + "'"))
                .isZero();
    }

    @Test
    @DisplayName("닫기 요청이 있는 요청을 성공 상태로 만들면 지연 정합성 검사가 거절한다")
    void rejectsSucceededRequestWithCloseReason() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        request.startAttempt(attemptId(), NOW);
        request.requestClose(CloseReason.DISSOLVED, NOW);
        transaction.executeWithoutResult(status -> requests.update(request));
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    entityManager
                            .createNativeQuery("UPDATE pay_payment_request SET status = 'SUCCEEDED', finalized_at ="
                                    + " CURRENT_TIMESTAMP WHERE id = :id")
                            .setParameter("id", request.id().value())
                            .executeUpdate();
                    entityManager
                            .createNativeQuery("UPDATE pay_payment_attempt SET status = 'SUCCEEDED', resolved_at ="
                                    + " CURRENT_TIMESTAMP WHERE request_id = :id")
                            .setParameter("id", request.id().value())
                            .executeUpdate();
                    entityManager
                            .createNativeQuery("SET CONSTRAINTS ALL IMMEDIATE")
                            .executeUpdate();
                }))
                .hasStackTraceContaining("SUCCEEDED requires no close_reason");
        var actual = transaction.execute(
                status -> requests.findByIdForUpdate(request.id()).orElseThrow());
        assertThat(actual.status()).isEqualTo(PaymentRequestStatus.OPEN);
        assertThat(actual.closeReason()).isEqualTo(CloseReason.DISSOLVED);
        assertThat(actual.attempts().getFirst().status()).isEqualTo(PaymentAttemptStatus.REQUESTED);
    }

    @Test
    @DisplayName("성공 시도 없이 성공 요청을 직접 삽입하면 커밋 때 거절한다")
    void rejectsInsertedSuccessWithoutAttemptAtCommit() {
        // Given
        var template = original();
        transaction.executeWithoutResult(status -> requests.create(template));
        var id = requestId();
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    int inserted = entityManager
                            .createNativeQuery("""
                                INSERT INTO pay_payment_request
                                    (id, kind, group_type, group_id, post_id, participation_id, member_id, source_event_id,
                                     amount, deadline, status, reopened, created_at, finalized_at, refund_required, version)
                                SELECT :id, kind, group_type, group_id, post_id, participation_id, member_id, :sourceEventId,
                                       amount, deadline, 'SUCCEEDED', false, created_at, CURRENT_TIMESTAMP, false, 0
                                FROM pay_payment_request WHERE id = :templateId
                                """)
                            .setParameter("id", id.value())
                            .setParameter("sourceEventId", UUID.randomUUID())
                            .setParameter("templateId", template.id().value())
                            .executeUpdate();
                    assertThat(inserted).isEqualTo(1);
                }))
                .hasStackTraceContaining("SUCCEEDED requires exactly one successful attempt");
        assertThat(count("SELECT count(*) FROM pay_payment_request WHERE id = '" + id + "'"))
                .isZero();
    }

    @Test
    @DisplayName("요청과 금액이 다른 시도의 삽입은 거절한다")
    void rejectsAttemptAmountMismatch() {
        // Given
        var request = original();
        transaction.executeWithoutResult(status -> requests.create(request));
        var id = attemptId();
        // When / Then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    entityManager
                            .createNativeQuery(
                                    "INSERT INTO pay_payment_attempt (id, request_id, amount, status, created_at)"
                                            + " VALUES (:id, :requestId, :amount, 'REQUESTED', CURRENT_TIMESTAMP)")
                            .setParameter("id", id.value())
                            .setParameter("requestId", request.id().value())
                            .setParameter("amount", request.amount().value() + 1)
                            .executeUpdate();
                }))
                .hasStackTraceContaining("amount must match request amount");
        assertThat(count("SELECT count(*) FROM pay_payment_attempt WHERE id = '" + id + "'"))
                .isZero();
    }

    private void insertAttempt(PaymentRequestId requestId, String status) {
        execute("INSERT INTO pay_payment_attempt (id, request_id, amount, status, created_at) SELECT '"
                + UUID.randomUUID() + "', id, amount, '" + status
                + "', CURRENT_TIMESTAMP FROM pay_payment_request WHERE id = '" + requestId + "'");
    }

    private static <T extends Throwable> T findCause(Throwable failure, Class<T> type) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) return type.cast(cause);
        }
        throw new AssertionError("expected exception cause: " + type.getName(), failure);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
