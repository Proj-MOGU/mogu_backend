package com.mogu.payment.domain;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PaymentTestFixtures {
    public static final Instant NOW = Instant.parse("2027-01-15T03:04:05.123456789Z");
    public static final PaymentDeadlinePolicy POLICY = PaymentDeadlinePolicy.defaults();

    private PaymentTestFixtures() {}

    public static PaymentRequest original() {
        return original(UUID.randomUUID());
    }

    public static PaymentRequest original(UUID sourceEventId) {
        return PaymentRequest.openOriginal(
                requestId(),
                GroupType.DELIVERY,
                groupId(),
                postId(),
                participationId(),
                memberId(),
                sourceEventId,
                new Amount(15000),
                POLICY,
                NOW);
    }

    public static PaymentRequest subscription(ParticipationId participationId) {
        return PaymentRequest.openSubscription(
                requestId(),
                groupId(),
                participationId,
                memberId(),
                LocalDate.of(2027, 1, 15),
                new Amount(20000),
                POLICY,
                NOW);
    }

    public static PaymentRequest difference(PaymentRequestId originalId) {
        return PaymentRequest.openDifference(
                requestId(),
                GroupType.DELIVERY,
                groupId(),
                postId(),
                participationId(),
                memberId(),
                UUID.randomUUID(),
                originalId,
                new Amount(1000),
                POLICY,
                NOW);
    }

    public static PaymentRequestId requestId() {
        return new PaymentRequestId(UUID.randomUUID());
    }

    public static PaymentAttemptId attemptId() {
        return new PaymentAttemptId(UUID.randomUUID());
    }

    public static GroupId groupId() {
        return new GroupId(UUID.randomUUID());
    }

    public static PostId postId() {
        return new PostId(UUID.randomUUID());
    }

    public static ParticipationId participationId() {
        return new ParticipationId(UUID.randomUUID());
    }

    public static MemberId memberId() {
        return new MemberId(UUID.randomUUID());
    }
}
