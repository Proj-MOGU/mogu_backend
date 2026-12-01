package com.mogu.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import com.mogu.member.domain.MemberProfile;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ActiveProfiles("test")
@SpringBootTest(properties = "mogu.member.profile-image.cleanup-enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class ProfileImageCleanupRepositoryAdapterTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");
    private final ProfileImageCleanupRepositoryAdapter adapter;
    private final MemberProfileRepositoryAdapter profiles;
    private final TransactionTemplate transactions;
    private final JdbcTemplate jdbc;

    @Autowired
    ProfileImageCleanupRepositoryAdapterTest(
            ProfileImageCleanupRepositoryAdapter adapter,
            MemberProfileRepositoryAdapter profiles,
            PlatformTransactionManager transactionManager,
            DataSource dataSource) {
        this.adapter = adapter;
        this.profiles = profiles;
        this.transactions = new TransactionTemplate(transactionManager);
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @BeforeEach
    void clearCleanupRows() {
        jdbc.update("DELETE FROM member_profile_image_cleanup");
    }

    @Test
    @DisplayName("프로필이 없어도 업로드를 등록하고 두 시각을 마이크로초로 절삭한다")
    void registersUploadWithoutProfileAndTruncatesTimestamps() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        Instant now = NOW.plusNanos(789);
        Instant deleteAfter = now.plusSeconds(3600);

        // when
        register(key, id, deleteAfter, now);

        // then
        assertThat(profiles.existsById(id)).isFalse();
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(deleteAfter.truncatedTo(ChronoUnit.MICROS));
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW);
        assertThat(purpose(key.value())).isEqualTo("UPLOAD");
        assertThat(timestamp(key.value(), "confirm_until")).isEqualTo(deleteAfter.truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    @DisplayName("발급한 업로드는 한 번만 소비하고 없는 키는 소비하지 않는다")
    void consumesUploadOnlyOnce() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW.plusSeconds(3600), NOW);

        // when / then
        assertThat(consume(key, id, NOW)).isTrue();
        assertThat(consume(key, id, NOW)).isFalse();
        assertThat(consume(uploadKey(id), id, NOW)).isFalse();
        assertThat(exists(key.value())).isTrue();
        assertThat(purpose(key.value())).isEqualTo("DELETE");
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(600));
    }

    @Test
    @DisplayName("다른 회원은 업로드를 소비할 수 없으며 원래 회원의 대기는 남는다")
    void rejectsAnotherMemberWithoutConsumingUpload() {
        // given
        MemberId owner = memberId();
        ProfileImageUploadKey key = uploadKey(owner);
        register(key, owner, NOW.plusSeconds(3600), NOW);

        // when / then
        assertThat(consume(key, memberId(), NOW)).isFalse();
        assertThat(exists(key.value())).isTrue();
        assertThat(consume(key, owner, NOW)).isTrue();
    }

    @Test
    @DisplayName("만료 시각과 그 이후는 소비하지 않고 직전 마이크로초까지 소비한다")
    void rejectsExpiredUploadIncludingExactExpiration() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey expired = uploadKey(id);
        ProfileImageUploadKey boundary = uploadKey(id);
        ProfileImageUploadKey valid = uploadKey(id);
        for (ProfileImageUploadKey key : List.of(expired, boundary, valid)) {
            register(key, id, NOW, NOW.minusSeconds(3600));
        }

        // when / then
        assertThat(consume(expired, id, NOW.plusNanos(1000))).isFalse();
        assertThat(consume(boundary, id, NOW.plusNanos(789))).isFalse();
        assertThat(consume(valid, id, NOW.minusNanos(1000))).isTrue();
        assertThat(exists(expired.value())).isTrue();
        assertThat(exists(boundary.value())).isTrue();
    }

    @Test
    @DisplayName("두 트랜잭션이 같은 업로드를 동시에 소비하면 정확히 하나만 성공한다")
    void atomicallyConsumesConcurrentUpload() throws Exception {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW.plusSeconds(3600), NOW);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentConsume(key, id, ready, start));
            var second = executor.submit(() -> concurrentConsume(key, id, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            // then
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            start.countDown();
        }
        assertThat(exists(key.value())).isTrue();
        assertThat(purpose(key.value())).isEqualTo("DELETE");
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(600));
    }

    @Test
    @DisplayName("중복 업로드 등록은 기본 키 제약으로 실패하며 기존 행을 유지한다")
    void rejectsDuplicateUploadRegistration() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW.plusSeconds(3600), NOW);

        // when / then
        assertUniqueViolation(() -> register(key, memberId(), NOW.plusSeconds(7200), NOW.plusSeconds(60)));
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(3600));
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW);
    }

    @Test
    @DisplayName("삭제 예약은 없는 행을 삽입하고 시각을 마이크로초로 절삭한다")
    void insertsDeletionSchedule() {
        // given
        MemberId id = memberId();
        ProfileImageKey key = key(id);

        // when
        schedule(key, id, NOW.plusNanos(789));

        // then
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW);
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW);
        assertThat(adapter.findDueKeys(NOW, 50)).containsExactly(key.value());
        assertThat(purpose(key.value())).isEqualTo("DELETE");
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
    }

    @Test
    @DisplayName("삭제 예약은 생성 시각과 미래 삭제 시각을 구분하고 각각 마이크로초로 절삭한다")
    void schedulesFutureDeletionWithSeparateCreationTime() {
        // given
        MemberId id = memberId();
        ProfileImageKey key = key(id);
        Instant now = NOW.plusNanos(789);
        Instant deleteAfter = now.plusSeconds(600);

        // when
        transactions.executeWithoutResult(status -> adapter.scheduleDeletion(key, id, deleteAfter, now));

        // then
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW);
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(deleteAfter.truncatedTo(ChronoUnit.MICROS));
        assertThat(adapter.findDueKeys(NOW, 50)).isEmpty();
        assertThat(adapter.findDueKeys(NOW.plusSeconds(600).minusNanos(1000), 50))
                .isEmpty();
        assertThat(adapter.findDueKeys(NOW.plusSeconds(600), 50)).containsExactly(key.value());
    }

    @Test
    @DisplayName("삭제 예약 upsert는 더 이른 시각만 반영하고 원래 생성 시각과 소유자를 유지한다")
    void upsertsWithEarliestDeletionTime() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW.plusSeconds(3600), NOW.minusSeconds(60));

        // when
        schedule(key, id, NOW.plusSeconds(1800));
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(1800));
        schedule(key, memberId(), NOW.plusSeconds(2700));
        schedule(key, id, NOW.plusSeconds(1800));

        // then
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(1800));
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW.minusSeconds(60));
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(purpose(key.value())).isEqualTo("DELETE");
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
        assertThat(consume(key, id, NOW)).isFalse();
    }

    @Test
    @DisplayName("업로드 당기기는 모든 업로드 목적을 삭제로 바꾸고 이른 시각과 경계 및 다른 회원은 유지한다")
    void expeditesAllOwnersUploadsWithoutChangingDeletions() {
        // given
        MemberId id = memberId();
        MemberId otherId = memberId();
        ProfileImageUploadKey future = uploadKey(id);
        ProfileImageUploadKey overdue = uploadKey(id);
        ProfileImageUploadKey earlier = uploadKey(id);
        ProfileImageUploadKey boundary = uploadKey(id);
        ProfileImageUploadKey other = uploadKey(otherId);
        register(future, id, NOW.plusSeconds(3600), NOW.minusSeconds(60));
        register(overdue, id, NOW.minusSeconds(30), NOW.minusSeconds(60));
        register(earlier, id, NOW.plusSeconds(300), NOW.minusSeconds(60));
        register(boundary, id, NOW.plusSeconds(600), NOW.minusSeconds(60));
        register(other, otherId, NOW.plusSeconds(3600), NOW.minusSeconds(60));
        ProfileImageKey deletion = key(id);
        schedule(deletion, id, NOW.plusSeconds(7200));

        // when
        transactions.executeWithoutResult(
                status -> adapter.expediteUploads(id, NOW.plusSeconds(600).plusNanos(789)));
        transactions.executeWithoutResult(status -> adapter.expediteUploads(memberId(), NOW.plusSeconds(600)));

        // then
        assertThat(timestamp(future.value(), "delete_after")).isEqualTo(NOW.plusSeconds(600));
        assertThat(timestamp(overdue.value(), "delete_after")).isEqualTo(NOW.minusSeconds(30));
        assertThat(timestamp(earlier.value(), "delete_after")).isEqualTo(NOW.plusSeconds(300));
        assertThat(timestamp(boundary.value(), "delete_after")).isEqualTo(NOW.plusSeconds(600));
        assertThat(timestamp(other.value(), "delete_after")).isEqualTo(NOW.plusSeconds(3600));
        assertThat(timestamp(future.value(), "created_at")).isEqualTo(NOW.minusSeconds(60));
        for (ProfileImageUploadKey key : List.of(future, overdue, earlier, boundary)) {
            assertThat(purpose(key.value())).isEqualTo("DELETE");
            assertThat(timestamp(key.value(), "confirm_until")).isNull();
            assertThat(consume(key, id, NOW.minusSeconds(60))).isFalse();
        }
        assertThat(purpose(other.value())).isEqualTo("UPLOAD");
        assertThat(timestamp(other.value(), "confirm_until")).isEqualTo(NOW.plusSeconds(3600));
        assertThat(timestamp(deletion.value(), "delete_after")).isEqualTo(NOW.plusSeconds(7200));
        assertThat(purpose(deletion.value())).isEqualTo("DELETE");
        assertThat(timestamp(deletion.value(), "confirm_until")).isNull();
    }

    @Test
    @DisplayName("정리 연기는 기존 행의 삭제 시각을 미래 마이크로초로 갱신하고 현재 정리 대상에서 제외한다")
    void postponesExistingDeletionWithoutChangingCreationTimeOrOwner() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW, NOW.minusSeconds(60));
        Instant deleteAfter = NOW.plusSeconds(600).plusNanos(789);
        assertThat(adapter.findDueKeys(NOW, 50)).containsExactly(key.value());

        // when
        transactions.executeWithoutResult(status -> adapter.postpone(key.value(), deleteAfter));
        transactions.executeWithoutResult(status -> adapter.postpone(key.value(), NOW.plusSeconds(300)));

        // then
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(deleteAfter.truncatedTo(ChronoUnit.MICROS));
        assertThat(timestamp(key.value(), "confirm_until")).isEqualTo(NOW);
        assertThat(purpose(key.value())).isEqualTo("UPLOAD");
        assertThat(consume(key, id, NOW.plusSeconds(1))).isFalse();
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW.minusSeconds(60));
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(adapter.findDueKeys(NOW, 50)).isEmpty();
        assertThat(adapter.findDueKeys(NOW.plusSeconds(600).minusNanos(1000), 50))
                .isEmpty();
        assertThat(adapter.findDueKeys(NOW.plusSeconds(600), 50)).containsExactly(key.value());
    }

    @Test
    @DisplayName("없는 키의 정리 연기는 행을 삽입하지 않는다")
    void doesNotInsertMissingKeyWhenPostponing() {
        // given
        String missing = key(memberId()).value();

        // when
        transactions.executeWithoutResult(status -> adapter.postpone(missing, NOW.plusSeconds(600)));

        // then
        assertThat(exists(missing)).isFalse();
        assertThat(adapter.findDueKeys(NOW.plusSeconds(600), 50)).isEmpty();
    }

    @Test
    @DisplayName("정리 대상은 만료 시각 오름차순으로 제한하며 현재 시각과 같은 행도 포함한다")
    void findsDueKeysInOrderWithLimit() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey first = uploadKey(id);
        ProfileImageUploadKey second = uploadKey(id);
        ProfileImageUploadKey boundary = uploadKey(id);
        ProfileImageUploadKey future = uploadKey(id);
        register(second, id, NOW.minusSeconds(10), NOW.minusSeconds(60));
        register(future, id, NOW.plusNanos(1000), NOW.minusSeconds(60));
        register(first, id, NOW.minusSeconds(20), NOW.minusSeconds(60));
        register(boundary, id, NOW, NOW.minusSeconds(60));

        // when / then
        assertThat(adapter.findDueKeys(NOW.plusNanos(789), 2)).containsExactly(first.value(), second.value());
        assertThat(adapter.findDueKeys(NOW, 50)).containsExactly(first.value(), second.value(), boundary.value());
        assertThat(adapter.findDueKeys(NOW, 0)).isEmpty();
        assertThat(adapter.findDueKeys(NOW.minusSeconds(21), 50)).isEmpty();
    }

    @Test
    @DisplayName("만료된 행만 잠그고 미래 또는 없는 행은 잠그지 않는다")
    void locksOnlyDueRows() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey due = uploadKey(id);
        ProfileImageUploadKey future = uploadKey(id);
        register(due, id, NOW, NOW.minusSeconds(60));
        register(future, id, NOW.plusNanos(1000), NOW.minusSeconds(60));

        // when / then
        transactions.executeWithoutResult(status -> {
            assertThat(adapter.lockIfDue(due.value(), NOW.plusNanos(789))).isTrue();
            assertThat(adapter.lockIfDue(future.value(), NOW)).isFalse();
            assertThat(adapter.lockIfDue(uploadKey(id).value(), NOW)).isFalse();
        });
        assertThat(exists(due.value())).isTrue();
    }

    @Test
    @DisplayName("다른 트랜잭션이 잠근 행은 기다리지 않고 건너뛰며 잠금 해제 후 다시 잠근다")
    void skipsRowsLockedByAnotherTransaction() throws Exception {
        // given
        MemberId id = memberId();
        ProfileImageKey lockedKey = key(id);
        ProfileImageKey availableKey = key(id);
        schedule(lockedKey, id, NOW);
        schedule(availableKey, id, NOW);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var owner = executor.submit(() -> transactions.executeWithoutResult(status -> {
                assertThat(adapter.lockIfDue(lockedKey.value(), NOW)).isTrue();
                locked.countDown();
                await(release);
            }));
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                var contender = executor.submit(() -> transactions.execute(status -> {
                    assertThat(adapter.lockIfDue(availableKey.value(), NOW)).isTrue();
                    return adapter.lockIfDue(lockedKey.value(), NOW);
                }));

                // then
                assertThat(contender.get(5, TimeUnit.SECONDS)).isFalse();
            } finally {
                release.countDown();
            }
            owner.get(10, TimeUnit.SECONDS);
        }
        Boolean relocked = transactions.execute(status -> adapter.lockIfDue(lockedKey.value(), NOW));
        assertThat(relocked).isTrue();
    }

    @Test
    @DisplayName("정리 행은 프로필 삭제 뒤에도 남고 등록과 소비와 삭제는 함께 롤백된다")
    void retainsRowsAfterProfileDeletionAndRollsBackMutations() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        transactions.executeWithoutResult(status -> profiles.save(MemberProfile.create(id, NOW), NOW));
        register(key, id, NOW.plusSeconds(3600), NOW);

        // when
        transactions.executeWithoutResult(status -> profiles.delete(id));
        transactions.executeWithoutResult(status -> {
            assertThat(adapter.consumeUpload(key, id, NOW, NOW.plusSeconds(600)))
                    .isTrue();
            status.setRollbackOnly();
        });

        // then
        assertThat(profiles.existsById(id)).isFalse();
        assertThat(exists(key.value())).isTrue();
        assertThat(purpose(key.value())).isEqualTo("UPLOAD");
        assertThat(timestamp(key.value(), "confirm_until")).isEqualTo(NOW.plusSeconds(3600));
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(3600));
        transactions.executeWithoutResult(status -> {
            adapter.delete(key.value());
            status.setRollbackOnly();
        });
        assertThat(exists(key.value())).isTrue();
        ProfileImageUploadKey rolledBack = uploadKey(id);
        transactions.executeWithoutResult(status -> {
            adapter.registerUpload(rolledBack, id, NOW.plusSeconds(3600), NOW);
            status.setRollbackOnly();
        });
        assertThat(exists(rolledBack.value())).isFalse();
    }

    @Test
    @DisplayName("현재 형식이 아닌 과거 키도 조회와 잠금 및 삭제할 수 있으며 삭제는 멱등이다")
    void cleansLegacyStringKeys() {
        // given
        String legacy = "old/member/" + UUID.randomUUID() + ".gif";
        jdbc.update("""
            INSERT INTO member_profile_image_cleanup (object_key, member_id, purpose, delete_after, created_at)
            VALUES (?, ?, 'DELETE', ?, ?)
            """, legacy, UUID.randomUUID(), java.sql.Timestamp.from(NOW), java.sql.Timestamp.from(NOW));

        // when / then
        assertThat(adapter.findDueKeys(NOW, 50)).containsExactly(legacy);
        transactions.executeWithoutResult(status -> {
            assertThat(adapter.lockIfDue(legacy, NOW)).isTrue();
            assertThat(adapter.isReferencedByProfile(legacy)).isFalse();
            adapter.delete(legacy);
            adapter.delete(legacy);
        });
        assertThat(exists(legacy)).isFalse();
    }

    @Test
    @DisplayName("프로필 사진 키를 저장하고 지우면 참조 여부가 갱신되며 다른 키는 참조되지 않는다")
    void persistsAndClearsProfileImageReference() {
        // given
        MemberId id = memberId();
        ProfileImageKey key = key(id);
        transactions.executeWithoutResult(status -> profiles.save(MemberProfile.create(id, NOW), NOW));
        assertThat(adapter.isReferencedByProfile(key.value())).isFalse();

        // when
        transactions.executeWithoutResult(status -> {
            MemberProfile profile = profiles.findByIdForUpdate(id).orElseThrow();
            profile.changeProfileImage(key, NOW.plusSeconds(1));
            profiles.update(profile);
        });

        // then
        assertThat(profiles.findById(id).orElseThrow().profileImageKey()).isEqualTo(key);
        assertThat(adapter.isReferencedByProfile(key.value())).isTrue();
        assertThat(adapter.isReferencedByProfile(key(id).value())).isFalse();
        transactions.executeWithoutResult(status -> {
            MemberProfile profile = profiles.findByIdForUpdate(id).orElseThrow();
            profile.removeProfileImage(NOW.plusSeconds(2));
            profiles.update(profile);
        });
        assertThat(profiles.findById(id).orElseThrow().profileImageKey()).isNull();
        assertThat(adapter.isReferencedByProfile(key.value())).isFalse();
    }

    @Test
    @DisplayName("사진 키 UNIQUE는 두 프로필의 같은 객체 사용을 막으며 사진 없는 프로필은 여러 개 허용한다")
    void enforcesUniqueProfileImageKeyButAllowsMultipleNulls() {
        // given
        MemberId first = memberId();
        MemberId second = memberId();
        ProfileImageKey key = key(first);
        transactions.executeWithoutResult(status -> {
            profiles.save(MemberProfile.create(first, NOW), NOW);
            profiles.save(MemberProfile.create(second, NOW), NOW);
            MemberProfile profile = profiles.findByIdForUpdate(first).orElseThrow();
            profile.changeProfileImage(key, NOW);
            profiles.update(profile);
        });

        // when / then
        assertUniqueViolation(() -> transactions.executeWithoutResult(status -> {
            MemberProfile profile = profiles.findByIdForUpdate(second).orElseThrow();
            profile.changeProfileImage(key, NOW);
            profiles.update(profile);
        }));
        assertThat(profiles.findById(first).orElseThrow().profileImageKey()).isEqualTo(key);
        assertThat(profiles.findById(second).orElseThrow().profileImageKey()).isNull();
    }

    @Test
    @DisplayName("소비는 전달된 삭제 시각을 마이크로초로 절삭하고 생성 시각과 소유자를 유지한다")
    void consumesWithExplicitDeletionTime() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW.plusSeconds(3600), NOW.minusSeconds(60));
        Instant deleteAfter = NOW.plusSeconds(1200).plusNanos(789);

        // when
        Boolean consumed =
                transactions.execute(status -> adapter.consumeUpload(key, id, NOW.plusNanos(789), deleteAfter));

        // then
        assertThat(consumed).isTrue();
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(1200));
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
        assertThat(timestamp(key.value(), "created_at")).isEqualTo(NOW.minusSeconds(60));
        assertThat(storedMemberId(key.value())).isEqualTo(id.value());
        assertThat(purpose(key.value())).isEqualTo("DELETE");
    }

    @Test
    @DisplayName("삭제 목적으로 직접 등록된 업로드 문자열은 소비할 수 없다")
    void doesNotConsumeDeletionPurpose() {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        schedule(key, id, NOW.plusSeconds(3600));

        // when / then
        assertThat(consume(key, id, NOW)).isFalse();
        assertThat(purpose(key.value())).isEqualTo("DELETE");
        assertThat(timestamp(key.value(), "confirm_until")).isNull();
        assertThat(timestamp(key.value(), "delete_after")).isEqualTo(NOW.plusSeconds(3600));
    }

    @Test
    @DisplayName("만료 경계에서 정리가 잠근 업로드는 소비하지 않고 만료 전 행은 정리가 건너뛴다")
    void rejectsExpiredUploadWhileCleanupHoldsLock() throws Exception {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey expired = uploadKey(id);
        ProfileImageUploadKey valid = uploadKey(id);
        register(expired, id, NOW, NOW.minusSeconds(60));
        register(valid, id, NOW.plusNanos(1000), NOW.minusSeconds(60));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var cleanup = executor.submit(() -> transactions.executeWithoutResult(status -> {
                assertThat(adapter.lockIfDue(valid.value(), NOW)).isFalse();
                assertThat(adapter.lockIfDue(expired.value(), NOW)).isTrue();
                locked.countDown();
                await(release);
            }));
            try {
                await(locked);
                var confirmation = executor.submit(() -> consume(expired, id, NOW));

                // then
                assertThat(confirmation.get(5, TimeUnit.SECONDS)).isFalse();
            } finally {
                release.countDown();
            }
            cleanup.get(10, TimeUnit.SECONDS);
        }
        assertThat(purpose(expired.value())).isEqualTo("UPLOAD");
        assertThat(consume(valid, id, NOW)).isTrue();
    }

    @Test
    @DisplayName("만료 직전에 시작한 소비도 경계 시각의 정리 잠금을 기다린 뒤 삭제된 행을 소비하지 못한다")
    void rejectsConsumptionAfterWaitingForCleanupAtExpirationBoundary() throws Exception {
        // given
        MemberId id = memberId();
        ProfileImageUploadKey key = uploadKey(id);
        register(key, id, NOW, NOW.minusSeconds(60));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var consumerPid = new CompletableFuture<Integer>();

        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            var cleanup = executor.submit(() -> transactions.executeWithoutResult(status -> {
                assertThat(adapter.lockIfDue(key.value(), NOW)).isTrue();
                locked.countDown();
                await(release);
                adapter.delete(key.value());
            }));
            try {
                await(locked);
                var confirmation = executor.submit(() -> transactions.execute(status -> {
                    consumerPid.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    return adapter.consumeUpload(key, id, NOW.minusNanos(1000), NOW.plusSeconds(600));
                }));
                int pid = consumerPid.get(5, TimeUnit.SECONDS);
                awaitDatabaseLockWait(pid);
                release.countDown();

                // then
                assertThat(confirmation.get(10, TimeUnit.SECONDS)).isFalse();
            } finally {
                release.countDown();
            }
            cleanup.get(10, TimeUnit.SECONDS);
        }
        assertThat(exists(key.value())).isFalse();
    }

    @Test
    @DisplayName("정리 테이블은 목적과 확정 만료 시각의 잘못된 조합을 CHECK 제약으로 거절한다")
    void rejectsInvalidPurposeAndConfirmationDeadline() {
        // given / when / then
        assertCheckViolation("UPLOAD", null);
        assertCheckViolation("DELETE", NOW);
        assertCheckViolation("INVALID", null);
    }

    private void assertCheckViolation(String purpose, Instant confirmUntil) {
        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO member_profile_image_cleanup
                            (object_key, member_id, purpose, confirm_until, delete_after, created_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                        uploadKey(memberId()).value(),
                        UUID.randomUUID(),
                        purpose,
                        confirmUntil == null ? null : java.sql.Timestamp.from(confirmUntil),
                        java.sql.Timestamp.from(NOW),
                        java.sql.Timestamp.from(NOW)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .isInstanceOfSatisfying(
                        SQLException.class,
                        cause -> assertThat(cause.getSQLState()).isEqualTo("23514"));
    }

    private void awaitDatabaseLockWait(int pid) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        do {
            if (Boolean.TRUE.equals(
                    jdbc.queryForObject("SELECT cardinality(pg_blocking_pids(?)) > 0", Boolean.class, pid))) {
                return;
            }
        } while (System.nanoTime() < deadline);
        throw new AssertionError("업로드 소비 트랜잭션이 정리 잠금을 기다리지 않았습니다");
    }

    private MemberId memberId() {
        return new MemberId(UUID.randomUUID());
    }

    private ProfileImageKey key(MemberId memberId) {
        return ProfileImageKey.issue(memberId, ProfileImageType.PNG);
    }

    private ProfileImageUploadKey uploadKey(MemberId memberId) {
        return ProfileImageUploadKey.issue(memberId, ProfileImageType.PNG);
    }

    private void schedule(ProfileImageUploadKey key, MemberId id, Instant now) {
        // 삭제 예약은 저장된 키 문자열을 복원하므로 업로드 키의 정리 행에도 적용할 수 있다.
        schedule(ProfileImageKey.reconstitute(key.value()), id, now);
    }

    private String purpose(String objectKey) {
        return jdbc.queryForObject(
                "SELECT purpose FROM member_profile_image_cleanup WHERE object_key = ?", String.class, objectKey);
    }

    private void register(ProfileImageUploadKey key, MemberId id, Instant confirmUntil, Instant now) {
        transactions.executeWithoutResult(status -> adapter.registerUpload(key, id, confirmUntil, now));
    }

    private boolean consume(ProfileImageUploadKey key, MemberId id, Instant now) {
        return Boolean.TRUE.equals(
                transactions.execute(status -> adapter.consumeUpload(key, id, now, NOW.plusSeconds(600))));
    }

    private void schedule(ProfileImageKey key, MemberId id, Instant now) {
        transactions.executeWithoutResult(status -> adapter.scheduleDeletion(key, id, now, now));
    }

    private boolean concurrentConsume(
            ProfileImageUploadKey key, MemberId id, CountDownLatch ready, CountDownLatch start) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            ready.countDown();
            await(start);
            return adapter.consumeUpload(key, id, NOW, NOW.plusSeconds(600));
        }));
    }

    private void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    private boolean exists(String objectKey) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM member_profile_image_cleanup WHERE object_key = ?)",
                Boolean.class,
                objectKey));
    }

    private UUID storedMemberId(String objectKey) {
        return jdbc.queryForObject(
                "SELECT member_id FROM member_profile_image_cleanup WHERE object_key = ?", UUID.class, objectKey);
    }

    private Instant timestamp(String objectKey, String column) {
        return jdbc.queryForObject(
                "SELECT confirm_until, delete_after, created_at FROM member_profile_image_cleanup WHERE object_key = ?",
                (row, index) -> row.getTimestamp(column) == null
                        ? null
                        : row.getTimestamp(column).toInstant(),
                objectKey);
    }

    private void assertUniqueViolation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .isInstanceOfSatisfying(
                        SQLException.class,
                        cause -> assertThat(cause.getSQLState()).isEqualTo("23505"));
    }
}
