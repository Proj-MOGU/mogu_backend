package com.mogu.payment.infrastructure;

import static com.mogu.payment.domain.PaymentTestFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.payment.domain.PaymentGroupAccountRepository;
import com.mogu.payment.domain.PaymentRequestRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

class PaymentGroupAccountRepositoryTest extends PaymentRepositoryIntegrationTest {
    private final PaymentGroupAccountRepository accounts;

    @Autowired
    PaymentGroupAccountRepositoryTest(
            EntityManager entityManager,
            PlatformTransactionManager manager,
            PaymentRequestRepository requests,
            PaymentGroupAccountRepository accounts) {
        super(entityManager, manager, requests);
        this.accounts = accounts;
    }

    @Test
    @DisplayName("계정 잠금은 없는 행을 만들고 다시 호출해도 한 행만 남긴다")
    void createsAndLocksAccountIdempotently() {
        // Given
        var group = groupId();
        // When
        transaction.executeWithoutResult(status -> accounts.lock(group));
        transaction.executeWithoutResult(status -> {
            accounts.lock(group);
            accounts.lock(group);
        });
        // Then
        assertThat(count("SELECT count(*) FROM pay_group_account WHERE group_id = '" + group + "'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("계정 잠금은 호출자의 트랜잭션이 없으면 거절한다")
    void requiresTransaction() {
        // Given / When / Then
        assertThatThrownBy(() -> accounts.lock(groupId()))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }
}
