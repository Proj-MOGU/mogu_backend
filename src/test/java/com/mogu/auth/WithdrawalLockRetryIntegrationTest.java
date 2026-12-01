package com.mogu.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mogu.auth.api.WithdrawalRequest;
import com.mogu.auth.application.NonceService;
import com.mogu.auth.support.IdentityIntegrationSupport;
import com.mogu.common.event.MemberWithdrawn;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Import(WithdrawalLockRetryIntegrationTest.LockConfiguration.class)
class WithdrawalLockRetryIntegrationTest extends IdentityIntegrationSupport {
    private final TransactionTemplate transactions;
    private final LockRows locks;
    private final LockListener listener;

    @Autowired
    WithdrawalLockRetryIntegrationTest(
            MockMvc mvc,
            JdbcClient jdbc,
            NonceService nonces,
            @Qualifier("authClock") Clock clock,
            JsonMapper json,
            PlatformTransactionManager manager,
            LockRows locks,
            LockListener listener) {
        super(mvc, jdbc, nonces, clock, json);
        assertThat(manager).isInstanceOf(JpaTransactionManager.class);
        this.transactions = new TransactionTemplate(manager);
        this.locks = locks;
        this.listener = listener;
    }

    @BeforeEach
    void createLockTables() {
        jdbc.sql("CREATE TABLE auth_test_withdrawal_lock (id integer PRIMARY KEY)")
                .update();
        jdbc.sql("INSERT INTO auth_test_withdrawal_lock VALUES (1), (2)").update();
        jdbc.sql("CREATE TABLE auth_test_withdrawal_commit (attempt integer)").update();
        listener.enabled = false;
        listener.attempts.set(0);
        listener.transactionIds.clear();
        listener.release = new CountDownLatch(1);
        listener.released = new CountDownLatch(1);
    }

    @AfterEach
    void dropLockTables() {
        listener.enabled = false;
        listener.release.countDown();
        jdbc.sql("DROP TABLE auth_test_withdrawal_commit").update();
        jdbc.sql("DROP TABLE auth_test_withdrawal_lock").update();
    }

    @Test
    @DisplayName("실제 PostgreSQL 교착은 탈퇴와 같은 JPA 트랜잭션 경계에서 비관적 잠금 예외로 변환된다")
    void translatesRealDeadlockThroughJpa() throws Exception {
        // given
        var locked = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            // when
            var first = executor.submit(() -> deadlock(1, 2, locked));
            var second = executor.submit(() -> deadlock(2, 1, locked));
            var failures = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)).stream()
                    .flatMap(Optional::stream)
                    .toList();
            // then
            assertThat(failures).hasSize(1);
            assertThat(failures.getFirst()).isInstanceOf(PessimisticLockingFailureException.class);
            Throwable cause = failures.getFirst();
            while (!(cause instanceof SQLException) && cause.getCause() != null) cause = cause.getCause();
            assertThat(cause)
                    .isInstanceOfSatisfying(
                            SQLException.class,
                            sql -> assertThat(sql.getSQLState()).isEqualTo("40P01"));
        }
    }

    private Optional<RuntimeException> deadlock(int first, int second, CountDownLatch locked) {
        try {
            transactions.executeWithoutResult(status -> {
                locks.lock(first);
                locked.countDown();
                await(locked);
                locks.lock(second);
            });
            return Optional.empty();
        } catch (RuntimeException exception) {
            return Optional.of(exception);
        }
    }

    @Test
    @DisplayName("첫 실제 잠금 실패는 롤백하고 같은 ID Token으로 새 트랜잭션에서 탈퇴를 한 번 커밋한다")
    void retriesActualLockFailureAndCommitsOnce() throws Exception {
        assertWithdrawalUnderLock(true);
    }

    @Test
    @DisplayName("두 번 모두 실제 잠금 실패면 503과 재시도 헤더를 반환하고 nonce와 계정 및 토큰을 보존한다")
    void rollsBackBothLockFailures() throws Exception {
        assertWithdrawalUnderLock(false);
    }

    private void assertWithdrawalUnderLock(boolean releaseAfterFirstFailure) throws Exception {
        // given
        var registered = register("kakao", "lock-retry", PHONE_A);
        String reauth = token("lock-retry");
        long usedNonces = count("auth_used_nonce");
        listener.releaseAfterFirstFailure = releaseAfterFirstFailure;
        listener.enabled = true;
        var held = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var holder = executor.submit(() -> {
                try {
                    transactions.executeWithoutResult(status -> {
                        locks.lock(1);
                        held.countDown();
                        await(listener.release);
                    });
                } finally {
                    listener.released.countDown();
                }
            });
            try {
                await(held);
                // when
                var response = mvc.perform(post("/api/auth/withdrawal")
                        .header(
                                "Authorization",
                                "Bearer " + registered.get("accessToken").asText())
                        .contentType("application/json")
                        .content(json.writeValueAsString(new WithdrawalRequest("kakao", reauth))));
                // then
                if (releaseAfterFirstFailure) {
                    response.andExpect(status().isNoContent());
                } else {
                    response.andExpect(status().isServiceUnavailable())
                            .andExpect(jsonPath("$.code").value("AUTH_RETRY_LATER"))
                            .andExpect(header().string("Retry-After", "1"));
                }
            } finally {
                listener.release.countDown();
                holder.get(20, TimeUnit.SECONDS);
            }
        }
        assertThat(listener.attempts.get()).isEqualTo(2);
        assertThat(listener.transactionIds).hasSize(2).doesNotHaveDuplicates();
        assertThat(count("auth_test_withdrawal_commit")).isEqualTo(releaseAfterFirstFailure ? 1 : 0);
        assertThat(count("auth_used_nonce")).isEqualTo(usedNonces + (releaseAfterFirstFailure ? 1 : 0));
        assertThat(jdbc.sql("SELECT status FROM auth_account")
                        .query(String.class)
                        .single())
                .isEqualTo(releaseAfterFirstFailure ? "WITHDRAWN" : "ACTIVE");
        assertThat(count("auth_social_identity")).isEqualTo(releaseAfterFirstFailure ? 0 : 1);
        assertThat(jdbc.sql("SELECT count(*) FROM auth_refresh_token WHERE revoked_at IS NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(releaseAfterFirstFailure ? 0 : 1);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Lock test timeout");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Lock test interrupted", exception);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class LockConfiguration {
        @Bean
        LockRows lockRows(EntityManager entityManager) {
            return new LockRows(entityManager);
        }

        @Bean
        LockListener lockListener(LockRows locks, JdbcClient jdbc) {
            return new LockListener(locks, jdbc);
        }
    }

    // 실제 Hibernate/JPA 예외가 Spring DAO 예외로 변환되는 Repository 경계.
    @Repository
    @TestComponent
    public static class LockRows {
        private final EntityManager entityManager;

        public LockRows(EntityManager entityManager) {
            this.entityManager = entityManager;
        }

        public void lock(int id) {
            entityManager
                    .createNativeQuery(
                            "SELECT id FROM auth_test_withdrawal_lock WHERE id = :id FOR UPDATE", Integer.class)
                    .setParameter("id", id)
                    .getSingleResult();
        }
    }

    public static class LockListener {
        private final LockRows locks;
        private final JdbcClient jdbc;
        final AtomicInteger attempts = new AtomicInteger();
        final List<Long> transactionIds = new CopyOnWriteArrayList<>();
        volatile boolean enabled;
        volatile boolean releaseAfterFirstFailure;
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);

        public LockListener(LockRows locks, JdbcClient jdbc) {
            this.locks = locks;
            this.jdbc = jdbc;
        }

        @EventListener
        public void withdrawn(MemberWithdrawn ignored) {
            if (!enabled) return;
            int attempt = attempts.incrementAndGet();
            transactionIds.add(
                    jdbc.sql("SELECT txid_current()").query(Long.class).single());
            jdbc.sql("INSERT INTO auth_test_withdrawal_commit VALUES (:attempt)")
                    .param("attempt", attempt)
                    .update();
            jdbc.sql("SET LOCAL lock_timeout = '100ms'").update();
            try {
                locks.lock(1);
            } catch (PessimisticLockingFailureException exception) {
                if (attempt == 1 && releaseAfterFirstFailure) {
                    release.countDown();
                    await(released);
                }
                throw exception;
            }
        }
    }
}
