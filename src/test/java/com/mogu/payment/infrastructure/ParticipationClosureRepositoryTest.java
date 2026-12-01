package com.mogu.payment.infrastructure;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.payment.domain.ParticipationClosure;
import com.mogu.payment.domain.ParticipationClosureReason;
import com.mogu.payment.domain.ParticipationClosureRepository;
import com.mogu.payment.domain.PaymentRequestRepository;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

class ParticipationClosureRepositoryTest extends PaymentRepositoryIntegrationTest {
    private final ParticipationClosureRepository closures;

    @Autowired
    ParticipationClosureRepositoryTest(
            EntityManager entityManager,
            PlatformTransactionManager manager,
            PaymentRequestRepository requests,
            ParticipationClosureRepository closures) {
        super(entityManager, manager, requests);
        this.closures = closures;
    }

    @Test
    @DisplayName("참여 종료를 기록하고 중복 참여와 사건은 무시하며 존재 여부를 조회한다")
    void recordsClosureIdempotently() {
        // Given
        var participation = participationId();
        var source = UUID.randomUUID();
        var closure = new ParticipationClosure(
                participation, groupId(), ParticipationClosureReason.MEMBER_WITHDRAWN, source, NOW);
        assertThat(transaction.<Boolean>execute(status -> closures.exists(participation)))
                .isFalse();
        // When / Then
        assertThat(transaction.<Boolean>execute(status -> closures.record(closure)))
                .isTrue();
        assertThat(transaction.<Boolean>execute(status -> closures.record(closure)))
                .isFalse();
        var sameParticipation = new ParticipationClosure(
                participation, groupId(), ParticipationClosureReason.EXPELLED, UUID.randomUUID(), NOW);
        var sameSource = new ParticipationClosure(
                participationId(), groupId(), ParticipationClosureReason.SANCTIONED, source, NOW);
        assertThat(transaction.<Boolean>execute(status -> closures.record(sameParticipation)))
                .isFalse();
        assertThat(transaction.<Boolean>execute(status -> closures.record(sameSource)))
                .isFalse();
        assertThat(transaction.<Boolean>execute(status -> closures.exists(participation)))
                .isTrue();
        assertThat(transaction.<Boolean>execute(status -> closures.exists(sameSource.participationId())))
                .isFalse();
        assertThat(count("SELECT count(*) FROM pay_participation_closure WHERE participation_id = '" + participation
                        + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("참여 종료 기록의 수정과 삭제는 트리거로 거절한다")
    void closureIsAppendOnly() {
        // Given
        var closure = new ParticipationClosure(
                participationId(), groupId(), ParticipationClosureReason.SANCTIONED, UUID.randomUUID(), NOW);
        transaction.executeWithoutResult(status -> closures.record(closure));
        // When / Then
        assertThatThrownBy(() ->
                        execute("UPDATE pay_participation_closure SET reason = 'EXPELLED' WHERE participation_id = '"
                                + closure.participationId() + "'"))
                .hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> execute("DELETE FROM pay_participation_closure WHERE participation_id = '"
                        + closure.participationId() + "'"))
                .hasStackTraceContaining("append-only");
    }
}
