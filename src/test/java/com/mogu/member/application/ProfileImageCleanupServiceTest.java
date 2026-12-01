package com.mogu.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.mogu.common.auth.MemberId;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

class ProfileImageCleanupServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456789Z");
    private static final Instant DB_NOW = NOW.truncatedTo(ChronoUnit.MICROS);
    private static final String KEY = "legacy/profile-image-with-old-format.png";
    private final ProfileImageCleanupRepository repository = mock(ProfileImageCleanupRepository.class);
    private final ProfileImageStorage storage = mock(ProfileImageStorage.class);
    private final RecordingTransactionManager transactions = new RecordingTransactionManager();
    private final ProfileImageCleanupService service = transactionalService();

    @Test
    @DisplayName("기한이 안 됐거나 다른 작업이 잠근 키는 객체와 대기 행을 건드리지 않는다")
    void skipsUnavailableCleanupEntry() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(false);
        // when
        service.cleanup(KEY);
        // then
        verify(repository).lockIfDue(KEY, DB_NOW);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(storage);
        assertThat(transactions.commits).isEqualTo(1);
        assertThat(transactions.rollbacks).isZero();
    }

    @Test
    @DisplayName("프로필이 참조하는 객체는 보존하고 잘못 남은 대기 행만 지운다")
    void preservesReferencedObject() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(true);
        when(repository.isReferencedByProfile(KEY)).thenReturn(true);
        // when
        service.cleanup(KEY);
        // then
        var order = inOrder(repository);
        order.verify(repository).lockIfDue(KEY, DB_NOW);
        order.verify(repository).isReferencedByProfile(KEY);
        order.verify(repository).delete(KEY);
        verifyNoInteractions(storage);
        assertThat(transactions.commits).isEqualTo(1);
    }

    @Test
    @DisplayName("기한이 지난 옛 형식 문자열 키는 객체 삭제 성공 뒤 대기 행을 지우고 커밋한다")
    void deletesObjectBeforeEntryInOneTransaction() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                    .isTrue();
            return true;
        });
        // when
        service.cleanup(KEY);
        // then
        var order = inOrder(repository, storage);
        order.verify(repository).lockIfDue(KEY, DB_NOW);
        order.verify(repository).isReferencedByProfile(KEY);
        order.verify(storage).delete(KEY);
        order.verify(repository).delete(KEY);
        assertThat(transactions.begins).isEqualTo(1);
        assertThat(transactions.commits).isEqualTo(1);
        assertThat(transactions.rollbacks).isZero();
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isFalse();
    }

    @Test
    @DisplayName("저장소 삭제 실패는 예외를 전파하고 트랜잭션을 롤백하여 대기 행을 보존한다")
    void rollsBackAndRetainsEntryOnStorageFailure() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(true);
        ProfileImageStorageException failure = new ProfileImageStorageException();
        doThrow(failure).when(storage).delete(KEY);
        // when / then
        assertThatThrownBy(() -> service.cleanup(KEY)).isSameAs(failure);
        verify(repository, never()).delete(KEY);
        assertThat(transactions.begins).isEqualTo(1);
        assertThat(transactions.commits).isZero();
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isFalse();
    }

    @Test
    @DisplayName("대기 행 삭제 실패도 롤백하고 재시도 때 객체 삭제부터 다시 수행한다")
    void retriesAfterQueueDeletionFailure() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(true);
        IllegalStateException failure = new IllegalStateException("queue unavailable");
        doThrow(failure).doNothing().when(repository).delete(KEY);
        // when
        assertThatThrownBy(() -> service.cleanup(KEY)).isSameAs(failure);
        service.cleanup(KEY);
        // then
        var order = inOrder(storage, repository);
        order.verify(storage).delete(KEY);
        order.verify(repository).delete(KEY);
        order.verify(storage).delete(KEY);
        order.verify(repository).delete(KEY);
        assertThat(transactions.begins).isEqualTo(2);
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(transactions.commits).isEqualTo(1);
    }

    @Test
    @DisplayName("참조 검사에 실패하면 객체와 대기 행을 보존하고 롤백한다")
    void rollsBackOnReferenceCheckFailure() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(true);
        IllegalStateException failure = new IllegalStateException("reference lookup unavailable");
        when(repository.isReferencedByProfile(KEY)).thenThrow(failure);
        // when / then
        assertThatThrownBy(() -> service.cleanup(KEY)).isSameAs(failure);
        verifyNoInteractions(storage);
        verify(repository, never()).delete(KEY);
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(transactions.commits).isZero();
    }

    @Test
    @DisplayName("정리 실패 롤백 후 재시도 시각은 새 트랜잭션으로 마이크로초까지 저장한다")
    void postponesInNewTransactionAfterCleanupRollback() {
        // given
        when(repository.lockIfDue(KEY, DB_NOW)).thenReturn(true);
        doThrow(new ProfileImageStorageException()).when(storage).delete(KEY);
        Instant retryAt = NOW.plusSeconds(300);
        when(repository.isReferencedByProfile(KEY)).thenReturn(false);
        // when
        assertThatThrownBy(() -> service.cleanup(KEY)).isInstanceOf(ProfileImageStorageException.class);
        service.postpone(KEY, retryAt);
        // then
        verify(repository).postpone(KEY, retryAt.truncatedTo(ChronoUnit.MICROS));
        assertThat(transactions.lastPropagation).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThat(transactions.begins).isEqualTo(2);
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(transactions.commits).isEqualTo(1);
        verify(repository, never()).delete(KEY);
    }

    @Test
    @DisplayName("재시도 시각 갱신이 실패하면 별도 트랜잭션을 롤백한다")
    void rollsBackFailedPostponement() {
        // given
        Instant retryAt = DB_NOW.plusSeconds(300);
        IllegalStateException failure = new IllegalStateException("queue unavailable");
        doThrow(failure).when(repository).postpone(KEY, retryAt);
        // when / then
        assertThatThrownBy(() -> service.postpone(KEY, retryAt)).isSameAs(failure);
        assertThat(transactions.begins).isEqualTo(1);
        assertThat(transactions.commits).isZero();
        assertThat(transactions.rollbacks).isEqualTo(1);
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("복사본 정리 등록은 별도 트랜잭션에서 마이크로초 정밀도로 예약하고 커밋한다")
    void registersCopyInNewTransaction() {
        // given
        MemberId memberId = new MemberId(UUID.randomUUID());
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        Instant deleteAfter = NOW.plus(Duration.ofHours(1));
        doAnswer(invocation -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isTrue();
                    return null;
                })
                .when(repository)
                .scheduleDeletion(key, memberId, deleteAfter.truncatedTo(ChronoUnit.MICROS), DB_NOW);
        // when
        service.registerCopy(key, memberId, deleteAfter, NOW);
        // then
        verify(repository).scheduleDeletion(key, memberId, DB_NOW.plus(Duration.ofHours(1)), DB_NOW);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(storage);
        assertThat(transactions.lastPropagation).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThat(transactions.begins).isEqualTo(1);
        assertThat(transactions.commits).isEqualTo(1);
        assertThat(transactions.rollbacks).isZero();
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isFalse();
    }

    @Test
    @DisplayName("바깥 트랜잭션이 롤백되어도 복사본 정리 등록은 독립 트랜잭션으로 먼저 커밋된다")
    void commitsCopyRegistrationDespiteOuterRollback() {
        // given
        MemberId memberId = new MemberId(UUID.randomUUID());
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        Instant deleteAfter = DB_NOW.plus(Duration.ofHours(1));
        IllegalStateException failure = new IllegalStateException("confirmation failed");
        TransactionTemplate outer = new TransactionTemplate(transactions);
        // when / then
        assertThatThrownBy(() -> outer.executeWithoutResult(status -> {
                    Object outerTransaction = transactions.current;
                    doAnswer(invocation -> {
                                assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                                        .isTrue();
                                assertThat(transactions.current).isNotSameAs(outerTransaction);
                                return null;
                            })
                            .when(repository)
                            .scheduleDeletion(key, memberId, deleteAfter, DB_NOW);
                    service.registerCopy(key, memberId, deleteAfter, DB_NOW);
                    assertThat(transactions.current).isSameAs(outerTransaction);
                    assertThat(transactions.commits).isEqualTo(1);
                    assertThat(transactions.rollbacks).isZero();
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isTrue();
                    throw failure;
                }))
                .isSameAs(failure);
        verify(repository).scheduleDeletion(key, memberId, deleteAfter, DB_NOW);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(storage);
        assertThat(transactions.begins).isEqualTo(2);
        assertThat(transactions.suspensions).isEqualTo(1);
        assertThat(transactions.resumptions).isEqualTo(1);
        assertThat(transactions.commits).isEqualTo(1);
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isFalse();
    }

    @Test
    @DisplayName("복사본 정리 등록 실패는 예외를 전파하고 독립 트랜잭션을 롤백한다")
    void rollsBackFailedCopyRegistration() {
        // given
        MemberId memberId = new MemberId(UUID.randomUUID());
        ProfileImageKey key = ProfileImageKey.issue(memberId, ProfileImageType.PNG);
        Instant deleteAfter = DB_NOW.plus(Duration.ofHours(1));
        IllegalStateException failure = new IllegalStateException("queue unavailable");
        doThrow(failure).when(repository).scheduleDeletion(key, memberId, deleteAfter, DB_NOW);
        // when / then
        assertThatThrownBy(() -> service.registerCopy(key, memberId, deleteAfter, DB_NOW))
                .isSameAs(failure);
        assertThat(transactions.begins).isEqualTo(1);
        assertThat(transactions.commits).isZero();
        assertThat(transactions.rollbacks).isEqualTo(1);
        assertThat(transactions.lastPropagation).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isFalse();
        verifyNoInteractions(storage);
    }

    private ProfileImageCleanupService transactionalService() {
        ProfileImageCleanupService target =
                new ProfileImageCleanupService(repository, storage, Clock.fixed(NOW, ZoneOffset.UTC));
        TransactionInterceptor interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactions);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        ProxyFactory factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(interceptor);
        return (ProfileImageCleanupService) factory.getProxy();
    }

    private static class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private int begins;
        private int commits;
        private int rollbacks;
        private int lastPropagation;
        private int suspensions;
        private int resumptions;
        private Resource current;

        @Override
        protected Object doGetTransaction() {
            return new Transaction(current);
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            Resource resource = ((Transaction) transaction).resource;
            return resource != null && resource.active;
        }

        @Override
        protected Object doSuspend(Object transaction) {
            suspensions++;
            Resource suspended = ((Transaction) transaction).resource;
            ((Transaction) transaction).resource = null;
            current = null;
            return suspended;
        }

        @Override
        protected void doResume(Object transaction, Object suspendedResources) {
            resumptions++;
            current = (Resource) suspendedResources;
            ((Transaction) transaction).resource = current;
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            ((Transaction) transaction).resource.active = false;
            current = null;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            current = new Resource();
            current.active = true;
            ((Transaction) transaction).resource = current;
            begins++;
            lastPropagation = definition.getPropagationBehavior();
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commits++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbacks++;
        }

        private static class Transaction {
            private Resource resource;

            private Transaction(Resource resource) {
                this.resource = resource;
            }
        }

        private static class Resource {
            private boolean active;
        }
    }
}
