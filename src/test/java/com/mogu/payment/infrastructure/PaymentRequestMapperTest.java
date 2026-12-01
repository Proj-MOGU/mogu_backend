package com.mogu.payment.infrastructure;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.payment.domain.Amount;
import com.mogu.payment.domain.CloseReason;
import com.mogu.payment.domain.ExpiryReason;
import com.mogu.payment.domain.GroupType;
import com.mogu.payment.domain.ParticipationId;
import com.mogu.payment.domain.PaymentAttempt;
import com.mogu.payment.domain.PaymentAttemptId;
import com.mogu.payment.domain.PaymentAttemptStatus;
import com.mogu.payment.domain.PaymentRequest;
import com.mogu.payment.domain.PaymentRequestId;
import com.mogu.payment.domain.PaymentRequestKind;
import com.mogu.payment.domain.PaymentRequestStatus;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PaymentRequestMapperTest {
    private static final UUID ID = UUID.randomUUID();
    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID POST = UUID.randomUUID();
    private static final UUID PARTICIPATION = UUID.randomUUID();
    private static final UUID MEMBER = UUID.randomUUID();
    private static final UUID SOURCE = UUID.randomUUID();
    private static final UUID ORIGINAL = UUID.randomUUID();
    private static final UUID ATTEMPT = UUID.randomUUID();
    private static final LocalDate CYCLE = LocalDate.of(2027, 1, 15);
    private final PaymentRequestMapper mapper = new PaymentRequestMapper();

    enum Shape {
        ORIGINAL,
        SUBSCRIPTION,
        DIFFERENCE,
        EXPIRED,
        SUCCEEDED
    }

    @ParameterizedTest
    @EnumSource(Shape.class)
    @DisplayName("엔티티에서 도메인으로 식별자와 널 상태와 시도를 명시적으로 복원한다")
    void mapsToDomain(Shape shape) {
        // Given
        boolean subscription = shape == Shape.SUBSCRIPTION;
        boolean expired = shape == Shape.EXPIRED;
        boolean succeeded = shape == Shape.SUCCEEDED;
        boolean difference = shape == Shape.DIFFERENCE;
        var entity = new PaymentRequestJpaEntity(
                ID,
                difference ? PaymentRequestKind.DIFFERENCE : PaymentRequestKind.ORIGINAL,
                subscription ? GroupType.SUBSCRIPTION : GroupType.GROUP_PURCHASE,
                GROUP,
                subscription ? null : POST,
                PARTICIPATION,
                MEMBER,
                subscription ? null : SOURCE,
                subscription ? CYCLE : null,
                difference ? ORIGINAL : null,
                34500,
                NOW.plusSeconds(500),
                expired
                        ? PaymentRequestStatus.EXPIRED
                        : succeeded ? PaymentRequestStatus.SUCCEEDED : PaymentRequestStatus.OPEN,
                expired ? ExpiryReason.PARTICIPATION_ENDED : null,
                expired ? CloseReason.PARTICIPATION_ENDED : null,
                expired,
                NOW,
                expired || succeeded ? NOW.plusSeconds(100) : null,
                expired,
                9);
        entity.setAttempts(List.of(
                new PaymentAttemptJpaEntity(ATTEMPT, ID, 34500, PaymentAttemptStatus.UNKNOWN, NOW, null),
                new PaymentAttemptJpaEntity(
                        UUID.randomUUID(), ID, 34500, PaymentAttemptStatus.SYSTEM_ERROR, NOW, NOW.plusSeconds(1))));
        // When
        var domain = mapper.toDomain(entity);
        // Then
        assertThat(domain.id()).isEqualTo(new PaymentRequestId(ID));
        assertThat(domain.kind()).isEqualTo(difference ? PaymentRequestKind.DIFFERENCE : PaymentRequestKind.ORIGINAL);
        assertThat(domain.groupType()).isEqualTo(subscription ? GroupType.SUBSCRIPTION : GroupType.GROUP_PURCHASE);
        assertThat(domain.groupId()).isEqualTo(new GroupId(GROUP));
        assertThat(domain.postId()).isEqualTo(subscription ? null : new PostId(POST));
        assertThat(domain.participationId()).isEqualTo(new ParticipationId(PARTICIPATION));
        assertThat(domain.memberId()).isEqualTo(new MemberId(MEMBER));
        assertThat(domain.sourceEventId()).isEqualTo(subscription ? null : SOURCE);
        assertThat(domain.cycleDate()).isEqualTo(subscription ? CYCLE : null);
        assertThat(domain.originalRequestId()).isEqualTo(difference ? new PaymentRequestId(ORIGINAL) : null);
        assertThat(domain.amount()).isEqualTo(new Amount(34500));
        assertThat(domain.deadline()).isEqualTo(NOW.plusSeconds(500));
        assertThat(domain.status())
                .isEqualTo(
                        expired
                                ? PaymentRequestStatus.EXPIRED
                                : succeeded ? PaymentRequestStatus.SUCCEEDED : PaymentRequestStatus.OPEN);
        assertThat(domain.expiryReason()).isEqualTo(expired ? ExpiryReason.PARTICIPATION_ENDED : null);
        assertThat(domain.closeReason()).isEqualTo(expired ? CloseReason.PARTICIPATION_ENDED : null);
        assertThat(domain.isReopened()).isEqualTo(expired);
        assertThat(domain.createdAt()).isEqualTo(NOW);
        assertThat(domain.finalizedAt()).isEqualTo(expired || succeeded ? NOW.plusSeconds(100) : null);
        assertThat(domain.isRefundRequired()).isEqualTo(expired);
        assertThat(domain.version()).isEqualTo(9);
        assertThat(domain.histories()).isEmpty();
        assertThat(domain.attempts()).hasSize(2);
        assertThat(domain.attempts().getFirst()).satisfies(a -> {
            assertThat(a.id()).isEqualTo(new PaymentAttemptId(ATTEMPT));
            assertThat(a.amount()).isEqualTo(new Amount(34500));
            assertThat(a.status()).isEqualTo(PaymentAttemptStatus.UNKNOWN);
            assertThat(a.createdAt()).isEqualTo(NOW);
            assertThat(a.resolvedAt()).isNull();
        });
        assertThat(domain.attempts().getLast().status()).isEqualTo(PaymentAttemptStatus.SYSTEM_ERROR);
        assertThat(domain.attempts().getLast().resolvedAt()).isEqualTo(NOW.plusSeconds(1));
    }

    @ParameterizedTest
    @EnumSource(Shape.class)
    @DisplayName("도메인에서 엔티티로 모든 칸과 시도를 옮기고 시각을 마이크로초로 자른다")
    void mapsToJpaEntity(Shape shape) {
        // Given
        boolean subscription = shape == Shape.SUBSCRIPTION;
        boolean expired = shape == Shape.EXPIRED;
        boolean succeeded = shape == Shape.SUCCEEDED;
        boolean difference = shape == Shape.DIFFERENCE;
        var domain = PaymentRequest.reconstitute(
                new PaymentRequestId(ID),
                difference ? PaymentRequestKind.DIFFERENCE : PaymentRequestKind.ORIGINAL,
                subscription ? GroupType.SUBSCRIPTION : GroupType.DELIVERY,
                new GroupId(GROUP),
                subscription ? null : new PostId(POST),
                new ParticipationId(PARTICIPATION),
                new MemberId(MEMBER),
                subscription ? null : SOURCE,
                subscription ? CYCLE : null,
                difference ? new PaymentRequestId(ORIGINAL) : null,
                new Amount(12300),
                NOW.plusSeconds(50),
                expired
                        ? PaymentRequestStatus.EXPIRED
                        : succeeded ? PaymentRequestStatus.SUCCEEDED : PaymentRequestStatus.OPEN,
                expired ? ExpiryReason.DISSOLVED : null,
                expired ? CloseReason.DISSOLVED : null,
                expired,
                NOW,
                expired || succeeded ? NOW.plusSeconds(30) : null,
                expired,
                7,
                List.of(PaymentAttempt.reconstitute(
                        new PaymentAttemptId(ATTEMPT),
                        new Amount(12300),
                        PaymentAttemptStatus.DECLINED,
                        NOW,
                        NOW.plusSeconds(10))));
        // When
        var entity = mapper.toJpaEntity(domain);
        // Then
        assertThat(entity.getVersion()).isEqualTo(7);
        assertThat(entity.getId()).isEqualTo(ID);
        assertThat(entity.getKind())
                .isEqualTo(difference ? PaymentRequestKind.DIFFERENCE : PaymentRequestKind.ORIGINAL);
        assertThat(entity.getGroupType()).isEqualTo(subscription ? GroupType.SUBSCRIPTION : GroupType.DELIVERY);
        assertThat(entity.getGroupId()).isEqualTo(GROUP);
        assertThat(entity.getPostId()).isEqualTo(subscription ? null : POST);
        assertThat(entity.getParticipationId()).isEqualTo(PARTICIPATION);
        assertThat(entity.getMemberId()).isEqualTo(MEMBER);
        assertThat(entity.getSourceEventId()).isEqualTo(subscription ? null : SOURCE);
        assertThat(entity.getCycleDate()).isEqualTo(subscription ? CYCLE : null);
        assertThat(entity.getOriginalRequestId()).isEqualTo(difference ? ORIGINAL : null);
        assertThat(entity.getAmount()).isEqualTo(12300);
        assertThat(entity.getDeadline()).isEqualTo(NOW.plusSeconds(50).truncatedTo(ChronoUnit.MICROS));
        assertThat(entity.getStatus())
                .isEqualTo(
                        expired
                                ? PaymentRequestStatus.EXPIRED
                                : succeeded ? PaymentRequestStatus.SUCCEEDED : PaymentRequestStatus.OPEN);
        assertThat(entity.getExpiryReason()).isEqualTo(expired ? ExpiryReason.DISSOLVED : null);
        assertThat(entity.getCloseReason()).isEqualTo(expired ? CloseReason.DISSOLVED : null);
        assertThat(entity.isReopened()).isEqualTo(expired);
        assertThat(entity.getCreatedAt()).isEqualTo(NOW.truncatedTo(ChronoUnit.MICROS));
        assertThat(entity.getFinalizedAt())
                .isEqualTo(expired || succeeded ? NOW.plusSeconds(30).truncatedTo(ChronoUnit.MICROS) : null);
        assertThat(entity.isRefundRequired()).isEqualTo(expired);
        assertThat(entity.getAttempts()).singleElement().satisfies(a -> {
            assertThat(a.getId()).isEqualTo(ATTEMPT);
            assertThat(a.getRequestId()).isEqualTo(ID);
            assertThat(a.getAmount()).isEqualTo(12300);
            assertThat(a.getStatus()).isEqualTo(PaymentAttemptStatus.DECLINED);
            assertThat(a.getCreatedAt()).isEqualTo(NOW.truncatedTo(ChronoUnit.MICROS));
            assertThat(a.getResolvedAt()).isEqualTo(NOW.plusSeconds(10).truncatedTo(ChronoUnit.MICROS));
        });
    }
}
