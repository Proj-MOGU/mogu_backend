package com.mogu.payment.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class PaymentRequest {
    private final PaymentRequestId id;
    private final PaymentRequestKind kind;
    private final GroupType groupType;
    private final GroupId groupId;
    private final PostId postId;
    private final ParticipationId participationId;
    private final MemberId memberId;
    private final UUID sourceEventId;
    private final LocalDate cycleDate;
    private final PaymentRequestId originalRequestId;
    private final Amount amount;
    private Instant deadline;
    private PaymentRequestStatus status;
    private ExpiryReason expiryReason;
    private CloseReason closeReason;
    private boolean reopened;
    private final Instant createdAt;
    private Instant finalizedAt;
    private boolean refundRequired;
    private long version;
    private final List<PaymentAttempt> attempts;
    private final List<PaymentHistory> histories = new ArrayList<>();

    private PaymentRequest(
            PaymentRequestId id,
            PaymentRequestKind kind,
            GroupType groupType,
            GroupId groupId,
            PostId postId,
            ParticipationId participationId,
            MemberId memberId,
            UUID sourceEventId,
            LocalDate cycleDate,
            PaymentRequestId originalRequestId,
            Amount amount,
            Instant deadline,
            PaymentRequestStatus status,
            ExpiryReason expiryReason,
            CloseReason closeReason,
            boolean reopened,
            Instant createdAt,
            Instant finalizedAt,
            boolean refundRequired,
            long version,
            List<PaymentAttempt> attempts) {
        this.id = id;
        this.kind = kind;
        this.groupType = groupType;
        this.groupId = groupId;
        this.postId = postId;
        this.participationId = participationId;
        this.memberId = memberId;
        this.sourceEventId = sourceEventId;
        this.cycleDate = cycleDate;
        this.originalRequestId = originalRequestId;
        this.amount = amount;
        this.deadline = deadline;
        this.status = status;
        this.expiryReason = expiryReason;
        this.closeReason = closeReason;
        this.reopened = reopened;
        this.createdAt = createdAt;
        this.finalizedAt = finalizedAt;
        this.refundRequired = refundRequired;
        this.version = version;
        this.attempts = new ArrayList<>(attempts);
    }

    public static PaymentRequest reconstitute(
            PaymentRequestId id,
            PaymentRequestKind kind,
            GroupType groupType,
            GroupId groupId,
            PostId postId,
            ParticipationId participationId,
            MemberId memberId,
            UUID sourceEventId,
            LocalDate cycleDate,
            PaymentRequestId originalRequestId,
            Amount amount,
            Instant deadline,
            PaymentRequestStatus status,
            ExpiryReason expiryReason,
            CloseReason closeReason,
            boolean reopened,
            Instant createdAt,
            Instant finalizedAt,
            boolean refundRequired,
            long version,
            List<PaymentAttempt> attempts) {
        return new PaymentRequest(
                id,
                kind,
                groupType,
                groupId,
                postId,
                participationId,
                memberId,
                sourceEventId,
                cycleDate,
                originalRequestId,
                amount,
                deadline,
                status,
                expiryReason,
                closeReason,
                reopened,
                createdAt,
                finalizedAt,
                refundRequired,
                version,
                attempts);
    }

    public static PaymentRequest openOriginal(
            PaymentRequestId id,
            GroupType groupType,
            GroupId groupId,
            PostId postId,
            ParticipationId participationId,
            MemberId memberId,
            UUID sourceEventId,
            Amount amount,
            PaymentDeadlinePolicy policy,
            Instant now) {
        require(
                groupType != GroupType.SUBSCRIPTION && groupType != null,
                "original requires delivery or group purchase");
        return open(
                id,
                PaymentRequestKind.ORIGINAL,
                groupType,
                groupId,
                postId,
                participationId,
                memberId,
                sourceEventId,
                null,
                null,
                amount,
                policy,
                now);
    }

    public static PaymentRequest openSubscription(
            PaymentRequestId id,
            GroupId groupId,
            ParticipationId participationId,
            MemberId memberId,
            LocalDate cycleDate,
            Amount amount,
            PaymentDeadlinePolicy policy,
            Instant now) {
        return open(
                id,
                PaymentRequestKind.ORIGINAL,
                GroupType.SUBSCRIPTION,
                groupId,
                null,
                participationId,
                memberId,
                null,
                cycleDate,
                null,
                amount,
                policy,
                now);
    }

    public static PaymentRequest openDifference(
            PaymentRequestId id,
            GroupType groupType,
            GroupId groupId,
            PostId postId,
            ParticipationId participationId,
            MemberId memberId,
            UUID sourceEventId,
            PaymentRequestId originalRequestId,
            Amount amount,
            PaymentDeadlinePolicy policy,
            Instant now) {
        require(
                groupType != GroupType.SUBSCRIPTION && groupType != null,
                "difference requires delivery or group purchase");
        require(originalRequestId != null, "originalRequestId is required");
        return open(
                id,
                PaymentRequestKind.DIFFERENCE,
                groupType,
                groupId,
                postId,
                participationId,
                memberId,
                sourceEventId,
                null,
                originalRequestId,
                amount,
                policy,
                now);
    }

    private static PaymentRequest open(
            PaymentRequestId id,
            PaymentRequestKind kind,
            GroupType groupType,
            GroupId groupId,
            PostId postId,
            ParticipationId participationId,
            MemberId memberId,
            UUID sourceEventId,
            LocalDate cycleDate,
            PaymentRequestId originalRequestId,
            Amount amount,
            PaymentDeadlinePolicy policy,
            Instant now) {
        require(
                id != null
                        && groupId != null
                        && participationId != null
                        && memberId != null
                        && amount != null
                        && policy != null
                        && now != null,
                "required payment fields are missing");
        require(
                groupType == GroupType.SUBSCRIPTION ? cycleDate != null : sourceEventId != null && postId != null,
                "required group type fields are missing");
        PaymentRequest request = new PaymentRequest(
                id,
                kind,
                groupType,
                groupId,
                postId,
                participationId,
                memberId,
                sourceEventId,
                cycleDate,
                originalRequestId,
                amount,
                policy.deadlineFor(groupType, now, cycleDate),
                PaymentRequestStatus.OPEN,
                null,
                null,
                false,
                now,
                null,
                false,
                0,
                List.of());
        request.history(
                PaymentHistoryTarget.REQUEST, id.value(), PaymentHistoryEvent.REQUEST_OPENED, null, "OPEN", null, now);
        return request;
    }

    public PaymentAttempt startAttempt(PaymentAttemptId attemptId, Instant now) {
        require(attemptId != null && now != null, "attemptId and now are required");
        if (status != PaymentRequestStatus.OPEN) throw new PaymentStateException(PaymentErrorCode.REQUEST_FINALIZED);
        if (closeReason != null) throw new PaymentStateException(PaymentErrorCode.REQUEST_CLOSING);
        if (!now.isBefore(deadline)) throw new PaymentStateException(PaymentErrorCode.DEADLINE_PASSED);
        if (hasInProgressAttempt()) throw new PaymentStateException(PaymentErrorCode.ATTEMPT_IN_PROGRESS);
        if (attempts.stream().anyMatch(a -> a.id().equals(attemptId)))
            throw new PaymentStateException(PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        PaymentAttempt attempt = PaymentAttempt.requested(attemptId, amount, now);
        attempts.add(attempt);
        history(
                PaymentHistoryTarget.ATTEMPT,
                attemptId.value(),
                PaymentHistoryEvent.ATTEMPT_STARTED,
                null,
                "REQUESTED",
                null,
                now);
        return attempt;
    }

    public AttemptOutcome recordAttemptResult(PaymentAttemptId attemptId, PaymentAttemptStatus result, Instant now) {
        require(attemptId != null && result != null && now != null, "result fields are required");
        int index = -1;
        for (int i = 0; i < attempts.size(); i++)
            if (attempts.get(i).id().equals(attemptId)) {
                index = i;
                break;
            }
        if (index < 0) throw new PaymentStateException(PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        PaymentAttempt previous = attempts.get(index);
        if (previous.status() == result) return AttemptOutcome.ALREADY_RECORDED;
        PaymentAttempt next = previous.withResult(result, now);
        if (result == PaymentAttemptStatus.SUCCEEDED
                && attempts.stream().anyMatch(a -> a.status() == PaymentAttemptStatus.SUCCEEDED))
            throw new PaymentStateException(PaymentErrorCode.INVALID_ATTEMPT_TRANSITION);
        attempts.set(index, next);
        history(
                PaymentHistoryTarget.ATTEMPT,
                attemptId.value(),
                PaymentHistoryEvent.ATTEMPT_RESULT_RECORDED,
                previous.status().name(),
                result.name(),
                null,
                now);
        if (result == PaymentAttemptStatus.SUCCEEDED) {
            if (status == PaymentRequestStatus.OPEN && closeReason == null) {
                finalizeRequest(PaymentRequestStatus.SUCCEEDED, null, now);
                return AttemptOutcome.REQUEST_SUCCEEDED;
            }
            if (status == PaymentRequestStatus.OPEN)
                finalizeRequest(PaymentRequestStatus.EXPIRED, closingExpiryReason(), now);
            refundRequired = true;
            return AttemptOutcome.LATE_SUCCESS_REFUND_REQUIRED;
        }
        if (status == PaymentRequestStatus.OPEN && closeReason != null && !hasInProgressAttempt()) {
            finalizeRequest(PaymentRequestStatus.EXPIRED, closingExpiryReason(), now);
            return AttemptOutcome.REQUEST_EXPIRED;
        }
        return AttemptOutcome.ATTEMPT_RECORDED;
    }

    public CloseOutcome requestClose(CloseReason reason, Instant now) {
        require(reason != null && now != null, "close fields are required");
        if (status != PaymentRequestStatus.OPEN) return CloseOutcome.ALREADY_FINAL;
        if (closeReason != null) return CloseOutcome.ALREADY_REQUESTED;
        closeReason = reason;
        history(
                PaymentHistoryTarget.REQUEST,
                id.value(),
                PaymentHistoryEvent.CLOSE_REQUESTED,
                status.name(),
                status.name(),
                reason.name(),
                now);
        if (hasInProgressAttempt()) return CloseOutcome.PENDING_ATTEMPT;
        finalizeRequest(PaymentRequestStatus.EXPIRED, closingExpiryReason(), now);
        return CloseOutcome.EXPIRED;
    }

    public ExpiryOutcome expireIfDue(PaymentDeadlinePolicy policy, Instant now) {
        require(policy != null && now != null, "expiry fields are required");
        if (status != PaymentRequestStatus.OPEN || now.isBefore(deadline)) return ExpiryOutcome.NOT_DUE;
        if (hasInProgressAttempt()) return ExpiryOutcome.WAITING_FOR_ATTEMPT;
        boolean systemReason = attempts.stream()
                .anyMatch(a ->
                        a.status() == PaymentAttemptStatus.SYSTEM_ERROR || a.status() == PaymentAttemptStatus.NOT_PAID);
        if (systemReason && !reopened) {
            deadline = now.plus(policy.durationFor(groupType));
            reopened = true;
            history(
                    PaymentHistoryTarget.REQUEST,
                    id.value(),
                    PaymentHistoryEvent.REQUEST_REOPENED,
                    "OPEN",
                    "OPEN",
                    "SYSTEM",
                    now);
            return ExpiryOutcome.REOPENED;
        }
        finalizeRequest(
                PaymentRequestStatus.EXPIRED,
                systemReason ? ExpiryReason.SYSTEM : ExpiryReason.PARTICIPANT_UNPAID,
                now);
        return ExpiryOutcome.EXPIRED;
    }

    private boolean hasInProgressAttempt() {
        return attempts.stream().anyMatch(PaymentAttempt::isInProgress);
    }

    private ExpiryReason closingExpiryReason() {
        return ExpiryReason.valueOf(closeReason.name());
    }

    private void finalizeRequest(PaymentRequestStatus next, ExpiryReason reason, Instant now) {
        PaymentRequestStatus previous = status;
        status = next;
        expiryReason = reason;
        finalizedAt = now;
        history(
                PaymentHistoryTarget.REQUEST,
                id.value(),
                PaymentHistoryEvent.REQUEST_FINALIZED,
                previous.name(),
                next.name(),
                reason == null ? null : reason.name(),
                now);
    }

    private void history(
            PaymentHistoryTarget target,
            UUID targetId,
            PaymentHistoryEvent event,
            String previous,
            String next,
            String reason,
            Instant now) {
        histories.add(new PaymentHistory(UUID.randomUUID(), target, targetId, event, previous, next, reason, now));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    public List<PaymentAttempt> attempts() {
        return List.copyOf(attempts);
    }

    public List<PaymentHistory> histories() {
        return List.copyOf(histories);
    }

    public long version() {
        return version;
    }

    public void advanceVersion() {
        version++;
    }

    public void clearHistories(Set<UUID> ids) {
        histories.removeIf(history -> ids.contains(history.id()));
    }

    public PaymentRequestId id() {
        return id;
    }

    public PaymentRequestKind kind() {
        return kind;
    }

    public GroupType groupType() {
        return groupType;
    }

    public GroupId groupId() {
        return groupId;
    }

    public PostId postId() {
        return postId;
    }

    public ParticipationId participationId() {
        return participationId;
    }

    public MemberId memberId() {
        return memberId;
    }

    public UUID sourceEventId() {
        return sourceEventId;
    }

    public LocalDate cycleDate() {
        return cycleDate;
    }

    public PaymentRequestId originalRequestId() {
        return originalRequestId;
    }

    public Amount amount() {
        return amount;
    }

    public Instant deadline() {
        return deadline;
    }

    public PaymentRequestStatus status() {
        return status;
    }

    public ExpiryReason expiryReason() {
        return expiryReason;
    }

    public CloseReason closeReason() {
        return closeReason;
    }

    public boolean isReopened() {
        return reopened;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant finalizedAt() {
        return finalizedAt;
    }

    public boolean isRefundRequired() {
        return refundRequired;
    }
}
