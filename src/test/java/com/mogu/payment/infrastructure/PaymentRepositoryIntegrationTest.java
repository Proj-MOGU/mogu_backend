package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.PaymentRequestRepository;
import jakarta.persistence.EntityManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ActiveProfiles("test")
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Testcontainers(disabledWithoutDocker = true)
abstract class PaymentRepositoryIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    protected final EntityManager entityManager;
    protected final TransactionTemplate transaction;
    protected final PaymentRequestRepository requests;

    protected PaymentRepositoryIntegrationTest(
            EntityManager entityManager, PlatformTransactionManager manager, PaymentRequestRepository requests) {
        this.entityManager = entityManager;
        this.transaction = new TransactionTemplate(manager);
        this.requests = requests;
    }

    protected long count(String sql) {
        return transaction.execute(
                status -> ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue());
    }

    protected void execute(String sql) {
        transaction.executeWithoutResult(
                status -> entityManager.createNativeQuery(sql).executeUpdate());
    }
}
