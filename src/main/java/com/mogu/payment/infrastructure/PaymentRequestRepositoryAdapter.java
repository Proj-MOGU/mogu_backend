package com.mogu.payment.infrastructure;

import static com.mogu.payment.infrastructure.PaymentPersistenceTime.micros;

import com.mogu.payment.domain.ParticipationId;
import com.mogu.payment.domain.PaymentAttempt;
import com.mogu.payment.domain.PaymentAttemptStatus;
import com.mogu.payment.domain.PaymentHistory;
import com.mogu.payment.domain.PaymentRequest;
import com.mogu.payment.domain.PaymentRequestId;
import com.mogu.payment.domain.PaymentRequestRepository;
import com.mogu.payment.domain.PaymentRequestStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Query;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentRequestRepositoryAdapter implements PaymentRequestRepository {
    private final EntityManager entityManager;
    private final JpaPaymentRequestRepository repository;
    private final PaymentRequestMapper mapper = new PaymentRequestMapper();

    public PaymentRequestRepositoryAdapter(EntityManager entityManager, JpaPaymentRequestRepository repository) {
        this.entityManager = entityManager;
        this.repository = repository;
    }

    @Override
    public boolean create(PaymentRequest request) {
        if (request.status() != PaymentRequestStatus.OPEN
                || !request.attempts().isEmpty()
                || request.closeReason() != null
                || request.isReopened()) {
            throw new IllegalArgumentException("create accepts only a newly opened payment request");
        }
        PaymentRequestJpaEntity entity = mapper.toJpaEntity(request);
        Query insert = entityManager.createNativeQuery("""
            INSERT INTO pay_payment_request
                (id, kind, group_type, group_id, post_id, participation_id, member_id, source_event_id,
                 cycle_date, original_request_id, amount, deadline, status, expiry_reason, close_reason,
                 reopened, created_at, finalized_at, refund_required, version)
            VALUES (:id, :kind, :groupType, :groupId, :postId, :participationId, :memberId, :sourceEventId,
                    :cycleDate, :originalRequestId, :amount, :deadline, :status, :expiryReason, :closeReason,
                    :reopened, :createdAt, :finalizedAt, :refundRequired, :version)
            ON CONFLICT DO NOTHING
            """);
        insert.setParameter("id", entity.getId());
        insert.setParameter(
                "kind", entity.getKind() == null ? null : entity.getKind().name());
        insert.setParameter(
                "groupType",
                entity.getGroupType() == null ? null : entity.getGroupType().name());
        insert.setParameter("groupId", entity.getGroupId());
        insert.setParameter("postId", entity.getPostId());
        insert.setParameter("participationId", entity.getParticipationId());
        insert.setParameter("memberId", entity.getMemberId());
        insert.setParameter("sourceEventId", entity.getSourceEventId());
        insert.setParameter("cycleDate", entity.getCycleDate());
        insert.setParameter("originalRequestId", entity.getOriginalRequestId());
        insert.setParameter("amount", entity.getAmount());
        insert.setParameter("deadline", entity.getDeadline());
        insert.setParameter(
                "status", entity.getStatus() == null ? null : entity.getStatus().name());
        insert.setParameter(
                "expiryReason",
                entity.getExpiryReason() == null
                        ? null
                        : entity.getExpiryReason().name());
        insert.setParameter(
                "closeReason",
                entity.getCloseReason() == null ? null : entity.getCloseReason().name());
        insert.setParameter("reopened", entity.isReopened());
        insert.setParameter("createdAt", entity.getCreatedAt());
        insert.setParameter("finalizedAt", entity.getFinalizedAt());
        insert.setParameter("refundRequired", entity.isRefundRequired());
        insert.setParameter("version", entity.getVersion());
        if (insert.executeUpdate() == 0) return false;
        Set<UUID> historyIds = insertHistories(request);
        entityManager.flush();
        clearHistoriesAfterCommit(request, historyIds);
        return true;
    }

    @Override
    public Optional<PaymentRequest> findByIdForUpdate(PaymentRequestId id) {
        PaymentRequestJpaEntity entity =
                entityManager.find(PaymentRequestJpaEntity.class, id.value(), LockModeType.PESSIMISTIC_WRITE);
        if (entity == null) return Optional.empty();
        // A locking query can return an entity already cached in this persistence context.
        entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(mapper.toDomain(entity));
    }

    @Override
    public Optional<PaymentRequest> findBySourceEventId(UUID sourceEventId) {
        return repository.findBySourceEventId(sourceEventId).map(mapper::toDomain);
    }

    @Override
    public Optional<PaymentRequest> findSubscription(ParticipationId participationId, LocalDate cycleDate) {
        return repository
                .findByParticipationIdAndCycleDate(participationId.value(), cycleDate)
                .map(mapper::toDomain);
    }

    @Override
    public void update(PaymentRequest request) {
        PaymentRequestJpaEntity nextRequest = mapper.toJpaEntity(request);
        // Claim the version and lock the parent before changing attempts or the final request state.
        int updated = entityManager
                .createNativeQuery("""
                    UPDATE pay_payment_request SET version = version + 1 WHERE id = :id AND version = :version
                    """)
                .setParameter("id", nextRequest.getId())
                .setParameter("version", nextRequest.getVersion())
                .executeUpdate();
        if (updated != 1)
            throw new OptimisticLockingFailureException("payment request version does not match: " + request.id());
        PaymentRequestJpaEntity stored =
                entityManager.find(PaymentRequestJpaEntity.class, request.id().value());
        // Synchronize the cached version and scalar fields after the native compare-and-set update.
        entityManager.refresh(stored);
        List<PaymentAttemptJpaEntity> added = new ArrayList<>();
        for (PaymentAttempt attempt : request.attempts()) {
            PaymentAttemptJpaEntity next = mapper.toJpaEntity(attempt, request.id());
            PaymentAttemptJpaEntity existing = entityManager.find(
                    PaymentAttemptJpaEntity.class, attempt.id().value());
            if (existing == null) added.add(next);
            else {
                if (!existing.getRequestId().equals(request.id().value()))
                    throw new IllegalArgumentException("attempt belongs to another request");
                applyAttemptResult(existing, next);
            }
        }
        // Resolve the previous active attempt before inserting a retry (partial UNIQUE index).
        entityManager.flush();
        for (PaymentAttemptJpaEntity attempt : added) persistNewAttempt(attempt, stored);
        // New attempts must be inserted while the parent is still open and has no close request.
        entityManager
                .createNativeQuery("""
                    UPDATE pay_payment_request
                    SET deadline = :deadline, status = :status, expiry_reason = :expiryReason,
                        close_reason = :closeReason, reopened = :reopened, finalized_at = :finalizedAt,
                        refund_required = :refundRequired
                    WHERE id = :id
                    """)
                .setParameter("id", nextRequest.getId())
                .setParameter("deadline", nextRequest.getDeadline())
                .setParameter("status", nextRequest.getStatus().name())
                .setParameter(
                        "expiryReason",
                        nextRequest.getExpiryReason() == null
                                ? null
                                : nextRequest.getExpiryReason().name())
                .setParameter(
                        "closeReason",
                        nextRequest.getCloseReason() == null
                                ? null
                                : nextRequest.getCloseReason().name())
                .setParameter("reopened", nextRequest.isReopened())
                .setParameter("finalizedAt", nextRequest.getFinalizedAt())
                .setParameter("refundRequired", nextRequest.isRefundRequired())
                .executeUpdate();
        entityManager.refresh(stored);
        Set<UUID> historyIds = insertHistories(request);
        entityManager.flush();
        request.advanceVersion();
        clearHistoriesAfterCommit(request, historyIds);
    }

    private void persistNewAttempt(PaymentAttemptJpaEntity result, PaymentRequestJpaEntity stored) {
        PaymentAttemptJpaEntity initial = new PaymentAttemptJpaEntity(
                result.getId(),
                result.getRequestId(),
                result.getAmount(),
                PaymentAttemptStatus.REQUESTED,
                result.getCreatedAt(),
                null);
        stored.addAttempt(initial);
        entityManager.persist(initial);
        entityManager.flush();
        applyAttemptResult(initial, result);
    }

    private void applyAttemptResult(PaymentAttemptJpaEntity stored, PaymentAttemptJpaEntity result) {
        if (stored.getStatus() == PaymentAttemptStatus.REQUESTED
                && result.getStatus() == PaymentAttemptStatus.NOT_PAID) {
            stored.copyState(new PaymentAttemptJpaEntity(
                    result.getId(),
                    result.getRequestId(),
                    result.getAmount(),
                    PaymentAttemptStatus.UNKNOWN,
                    result.getCreatedAt(),
                    null));
            entityManager.flush();
        }
        stored.copyState(result);
        // Resolve each attempt before inserting the next retry (partial UNIQUE index).
        entityManager.flush();
    }

    private void clearHistoriesAfterCommit(PaymentRequest request, Set<UUID> historyIds) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                request.clearHistories(historyIds);
            }
        });
    }

    private Set<UUID> insertHistories(PaymentRequest request) {
        Set<UUID> historyIds = new HashSet<>();
        for (PaymentHistory history : request.histories()) {
            int inserted = entityManager
                    .createNativeQuery("""
                        INSERT INTO pay_payment_history
                        (id, target_type, target_id, event_type, previous_state, next_state, reason, occurred_at)
                        VALUES (:id, :targetType, :targetId, :eventType, :previousState, :nextState, :reason, :occurredAt)
                        ON CONFLICT (id) DO NOTHING
                        """)
                    .setParameter("id", history.id())
                    .setParameter("targetType", history.targetType().name())
                    .setParameter("targetId", history.targetId())
                    .setParameter("eventType", history.eventType().name())
                    .setParameter("previousState", history.previousState())
                    .setParameter("nextState", history.nextState())
                    .setParameter("reason", history.reason())
                    .setParameter("occurredAt", micros(history.occurredAt()))
                    .executeUpdate();
            if (inserted == 1) historyIds.add(history.id());
        }
        return Set.copyOf(historyIds);
    }
}
