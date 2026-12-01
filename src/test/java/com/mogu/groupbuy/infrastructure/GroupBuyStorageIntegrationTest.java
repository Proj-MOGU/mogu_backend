package com.mogu.groupbuy.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.event.RecruitmentPostCreated.PostType;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.ActorType;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupBuyRepository;
import com.mogu.groupbuy.domain.GroupStatus;
import com.mogu.groupbuy.domain.GroupType;
import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationEvent;
import com.mogu.groupbuy.domain.ParticipationEventType;
import com.mogu.groupbuy.domain.ParticipationRepository;
import com.mogu.groupbuy.domain.ParticipationStatus;
import com.mogu.groupbuy.domain.PaymentState;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ActiveProfiles("test")
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class GroupBuyStorageIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher publisher;
    private final TransactionTemplate transactions;
    private final GroupBuyRepository groups;
    private final ParticipationRepository participations;
    private final EntityManager entityManager;

    @Autowired
    GroupBuyStorageIntegrationTest(
            JdbcTemplate jdbc,
            ApplicationEventPublisher publisher,
            PlatformTransactionManager transactionManager,
            GroupBuyRepository groups,
            ParticipationRepository participations,
            EntityManager entityManager) {
        this.jdbc = jdbc;
        this.publisher = publisher;
        this.transactions = new TransactionTemplate(transactionManager);
        this.groups = groups;
        this.participations = participations;
        this.entityManager = entityManager;
    }

    @ParameterizedTest
    @EnumSource(
            value = PostType.class,
            names = {"GROUP_BUY", "DELIVERY"})
    @DisplayName("모집 글 사건을 받으면 그룹과 방장 참여와 방장 참여 사건을 함께 저장한다")
    void createsGroupHostAndEvent(PostType type) {
        // given
        RecruitmentPostCreated event = recruitment(type);
        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);

        // when
        transactions.executeWithoutResult(status -> publisher.publishEvent(event));

        // then
        Instant after = Instant.now().truncatedTo(ChronoUnit.MICROS);
        assertCounts(event, 1);
        var group = jdbc.queryForMap(
                "SELECT * FROM gb_group_buy WHERE post_id = ?", event.postId().value());
        UUID groupId = (UUID) group.get("id");
        assertThat(groupId).isNotNull();
        assertThat(group.get("type")).isEqualTo(type.name());
        assertThat(group.get("host_member_id")).isEqualTo(event.authorId().value());
        assertThat(group.get("post_id")).isEqualTo(event.postId().value());
        assertThat(group.get("status")).isEqualTo("ACTIVE");
        assertThat(((Timestamp) group.get("created_at")).toInstant())
                .isEqualTo(event.createdAt().truncatedTo(ChronoUnit.MICROS));
        var host = jdbc.queryForMap("SELECT * FROM gb_participation WHERE group_id = ?", groupId);
        UUID participationId = (UUID) host.get("id");
        assertThat(participationId).isNotNull();
        assertThat(host.get("group_id")).isEqualTo(groupId);
        assertThat(host.get("member_id")).isEqualTo(event.authorId().value());
        assertThat(host.get("joined_post_id")).isEqualTo(event.postId().value());
        assertThat(host.get("role")).isEqualTo("HOST");
        assertThat(host.get("status")).isEqualTo("ACTIVE");
        assertThat(host.get("payment_state")).isEqualTo("NOT_REQUIRED");
        assertThat(host.get("end_reason")).isNull();
        assertThat(((Timestamp) host.get("created_at")).toInstant())
                .isEqualTo(event.createdAt().truncatedTo(ChronoUnit.MICROS));
        var history =
                jdbc.queryForMap("SELECT * FROM gb_participation_event WHERE participation_id = ?", participationId);
        assertThat(history.get("id")).isNotNull();
        assertThat(history.get("participation_id")).isEqualTo(participationId);
        assertThat(history.get("group_id")).isEqualTo(groupId);
        assertThat(history.get("member_id")).isEqualTo(event.authorId().value());
        assertThat(history.get("event_type")).isEqualTo("HOST_JOINED");
        assertThat(history.get("from_status")).isNull();
        assertThat(history.get("to_status")).isEqualTo("ACTIVE");
        assertThat(history.get("from_payment_state")).isNull();
        assertThat(history.get("to_payment_state")).isEqualTo("NOT_REQUIRED");
        assertThat(((Timestamp) history.get("occurred_at")).toInstant())
                .isEqualTo(event.createdAt().truncatedTo(ChronoUnit.MICROS));
        assertThat(((Timestamp) history.get("recorded_at")).toInstant()).isBetween(before, after);
        assertThat(history.get("actor_type")).isEqualTo("DOMAIN_EVENT");
        assertThat(history.get("actor_id")).isEqualTo(event.authorId().value());
        assertThat(history.get("post_id")).isEqualTo(event.postId().value());
        assertThat(history.get("disposition_id")).isNull();
        assertThat(history.get("payment_id")).isNull();
        assertThat(history.get("cause_event_id")).isNull();
        assertThat(history.get("reason_code")).isNull();
        assertThat(history.get("reason_detail")).isNull();
        assertThat(jdbc.queryForObject(
                        "SELECT cardinality(report_ids) FROM gb_participation_event WHERE participation_id = ?",
                        Integer.class,
                        participationId))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("같거나 다른 트랜잭션에서 사건을 두 번 받아도 한 번만 저장한다")
    void ignoresDuplicateEvents(boolean sameTransaction) {
        // given
        var event = recruitment(PostType.GROUP_BUY);

        // when
        transactions.executeWithoutResult(status -> {
            publisher.publishEvent(event);
            if (sameTransaction) {
                publisher.publishEvent(event);
            }
        });
        if (!sameTransaction) {
            transactions.executeWithoutResult(status -> publisher.publishEvent(event));
        }

        // then
        assertCounts(event, 1);
    }

    @Test
    @DisplayName("구독 모집 글 사건은 예외 없이 무시한다")
    void ignoresSubscription() {
        // given
        var event = recruitment(PostType.SUBSCRIPTION);

        // when
        transactions.executeWithoutResult(status -> publisher.publishEvent(event));

        // then
        assertCounts(event, 0);
    }

    @Test
    @DisplayName("발행 트랜잭션이 롤백되면 그룹과 참여와 사건이 모두 사라진다")
    void rollsBackWithPublishingTransaction() {
        // given
        var event = recruitment(PostType.DELIVERY);

        // when
        transactions.executeWithoutResult(status -> {
            publisher.publishEvent(event);
            assertCounts(event, 1);
            status.setRollbackOnly();
        });

        // then
        assertCounts(event, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE", "DELETE", "TRUNCATE"})
    @DisplayName("사건 이력의 수정과 삭제와 비우기를 트리거가 거절한다")
    void rejectsEventMutation(String operation) {
        // given
        var event = recruitment(PostType.GROUP_BUY);
        transactions.executeWithoutResult(status -> publisher.publishEvent(event));
        String sql = switch (operation) {
            case "UPDATE" -> "UPDATE gb_participation_event SET reason_detail = 'changed' WHERE post_id = ?";
            case "DELETE" -> "DELETE FROM gb_participation_event WHERE post_id = ?";
            default -> "TRUNCATE gb_participation_event";
        };

        // when / then
        assertDatabaseFailure("P0001", "gb_participation_event", () -> {
            if (operation.equals("TRUNCATE")) {
                jdbc.execute(sql);
            } else {
                jdbc.update(sql, event.postId().value());
            }
        });
        assertCounts(event, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"gb_participation", "gb_group_buy"})
    @DisplayName("현재 상태 행의 삭제도 트리거가 거절한다")
    void rejectsStateDeletion(String table) {
        // given
        UUID group = insertGroup();
        UUID participation = insertParticipation(group, UUID.randomUUID(), "MEMBER", "ACTIVE", "UNPAID", null);
        UUID id = table.equals("gb_group_buy") ? group : participation;

        // when / then
        assertDatabaseFailure("P0001", table, () -> jdbc.update("DELETE FROM " + table + " WHERE id = ?", id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"gb_participation", "gb_group_buy"})
    @DisplayName("현재 상태 테이블의 비우기도 트리거가 거절한다")
    void rejectsStateTruncation(String table) {
        // given
        insertGroup();

        // when / then
        assertDatabaseFailure("P0001", table, () -> jdbc.execute("TRUNCATE " + table + " CASCADE"));
    }

    @Test
    @DisplayName("같은 그룹의 같은 회원은 진행 중 참여를 둘 만들 수 없다")
    void rejectsDuplicateOngoingParticipation() {
        // given
        UUID group = insertGroup();
        UUID member = UUID.randomUUID();
        insertParticipation(group, member, "MEMBER", "ACTIVE", "UNPAID", null);

        // when / then
        assertDatabaseFailure(
                "23505", null, () -> insertParticipation(group, member, "MEMBER", "PENDING_APPROVAL", "UNPAID", null));
    }

    @Test
    @DisplayName("이전 참여가 종료되었으면 같은 회원의 새 참여를 저장할 수 있다")
    void allowsParticipationAfterEnd() {
        // given
        UUID group = insertGroup();
        UUID member = UUID.randomUUID();
        insertParticipation(group, member, "MEMBER", "ENDED", "PAID", "LEFT");

        // when
        insertParticipation(group, member, "MEMBER", "ACTIVE", "UNPAID", null);

        // then
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation WHERE group_id = ? AND member_id = ?",
                        Long.class,
                        group,
                        member))
                .isEqualTo(2L);
    }

    @Test
    @DisplayName("종료한 방장이 있어도 같은 그룹에 방장 참여를 둘 만들 수 없다")
    void rejectsSecondHost() {
        // given
        UUID group = insertGroup();
        insertParticipation(group, UUID.randomUUID(), "HOST", "ENDED", "NOT_REQUIRED", "DISSOLVED");

        // when / then
        assertDatabaseFailure(
                "23505",
                null,
                () -> insertParticipation(group, UUID.randomUUID(), "HOST", "ACTIVE", "NOT_REQUIRED", null));
    }

    @Test
    @DisplayName("방장 미결제 상태는 데이터베이스에서도 거절한다")
    void rejectsUnpaidHost() {
        // given
        UUID group = insertGroup();

        // when / then
        assertDatabaseFailure(
                "23514", null, () -> insertParticipation(group, UUID.randomUUID(), "HOST", "ACTIVE", "UNPAID", null));
    }

    @Test
    @DisplayName("종료 사유 없는 종료 상태는 데이터베이스에서도 거절한다")
    void rejectsEndedWithoutReason() {
        // given
        UUID group = insertGroup();

        // when / then
        assertDatabaseFailure(
                "23514", null, () -> insertParticipation(group, UUID.randomUUID(), "MEMBER", "ENDED", "UNPAID", null));
    }

    @Test
    @DisplayName("종료되지 않은 참여의 종료 사유는 데이터베이스에서도 거절한다")
    void rejectsActiveWithReason() {
        // given
        UUID group = insertGroup();

        // when / then
        assertDatabaseFailure(
                "23514",
                null,
                () -> insertParticipation(group, UUID.randomUUID(), "MEMBER", "ACTIVE", "UNPAID", "LEFT"));
    }

    @Test
    @DisplayName("글 없는 공동구매 그룹은 데이터베이스에서도 거절한다")
    void rejectsGroupWithoutPost() {
        // given
        UUID id = UUID.randomUUID();
        UUID member = UUID.randomUUID();

        // when / then
        assertDatabaseFailure(
                "23514",
                null,
                () -> jdbc.update(
                        "INSERT INTO gb_group_buy (id, type, host_member_id, status, created_at, version)"
                                + " VALUES (?, 'GROUP_BUY', ?, 'ACTIVE', now(), 0)",
                        id,
                        member));
    }

    @Test
    @DisplayName("같은 참여를 다시 저장해도 저장한 사건은 다시 삽입하지 않는다")
    void savesOnlyPendingEvents() {
        // given
        GroupId group = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();
        Instant now = Instant.now();
        Participation participation = Participation.joinAsHost(UUID.randomUUID(), group, host, post, now, now);

        // when
        transactions.executeWithoutResult(status -> {
            groups.save(GroupBuy.createForPost(group, GroupType.GROUP_BUY, host, post, now));
            participations.save(participation);
            assertThat(participation.pendingEvents()).isEmpty();
            participations.save(participation);
        });
        transactions.executeWithoutResult(status -> participations.save(participation));

        // then
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation WHERE id = ?", Long.class, participation.id()))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation_event WHERE participation_id = ?",
                        Long.class,
                        participation.id()))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("사건 삽입이 실패하면 같은 트랜잭션의 그룹과 참여도 롤백한다")
    void rollsBackStateWhenEventInsertFails() {
        // given
        GroupId group = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();
        Instant now = Instant.now();
        Participation participation = Participation.joinAsHost(UUID.randomUUID(), group, host, post, now, now);

        // when / then
        assertDatabaseFailure(
                "23505",
                null,
                () -> transactions.executeWithoutResult(status -> {
                    groups.save(GroupBuy.createForPost(group, GroupType.GROUP_BUY, host, post, now));
                    ParticipationJpaEntity stored = new ParticipationMapper().toJpaEntity(participation);
                    entityManager.persist(stored);
                    ParticipationEvent event = participation.pendingEvents().getFirst();
                    // Pre-insert the event through JDBC so persisting the pending event violates its primary
                    // key.
                    entityManager.flush();
                    participation.markPersisted(stored.version());
                    jdbc.update("""
                        INSERT INTO gb_participation_event
                        (id, participation_id, group_id, member_id, event_type, to_status, to_payment_state,
                         occurred_at, recorded_at, actor_type)
                        VALUES (?, ?, ?, ?, 'HOST_JOINED', 'ACTIVE', 'NOT_REQUIRED', now(), now(), 'DOMAIN_EVENT')
                        """, event.id(), participation.id(), group.value(), host.value());
                    participations.save(participation);
                }));
        assertThat(participation.pendingEvents()).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM gb_group_buy WHERE id = ?", Long.class, group.value()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation WHERE id = ?", Long.class, participation.id()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation_event WHERE participation_id = ?",
                        Long.class,
                        participation.id()))
                .isZero();
    }

    @Test
    @DisplayName("신고 식별자 배열과 선택 근거를 하이버네이트로 저장하고 복원한다")
    void mapsPostgresUuidArray() {
        // given
        UUID group = insertGroup();
        UUID member = UUID.randomUUID();
        UUID participation = insertParticipation(group, member, "MEMBER", "ACTIVE", "UNPAID", null);
        UUID report1 = UUID.randomUUID();
        UUID report2 = UUID.randomUUID();
        UUID disposition = UUID.randomUUID();
        UUID cause = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ParticipationEvent event = new ParticipationEvent(
                UUID.randomUUID(),
                participation,
                new GroupId(group),
                new MemberId(member),
                ParticipationEventType.HOST_JOINED,
                null,
                ParticipationStatus.ACTIVE,
                null,
                PaymentState.NOT_REQUIRED,
                now,
                now,
                ActorType.DOMAIN_EVENT,
                member,
                null,
                disposition,
                List.of(report1, report2),
                payment,
                cause,
                "CODE",
                "상세 근거");

        // when
        ParticipationEvent restored = transactions.execute(status -> {
            ParticipationEventMapper mapper = new ParticipationEventMapper();
            entityManager.persist(mapper.toJpaEntity(event));
            entityManager.flush();
            entityManager.clear();
            return mapper.toDomain(entityManager.find(ParticipationEventJpaEntity.class, event.id()));
        });

        // then
        assertThat(restored).isEqualTo(event);
        assertThat(restored.reportIds()).containsExactly(report1, report2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("참여와 그룹 또는 회원이 다른 사건은 복합 외래 키가 거절한다")
    void rejectsMismatchedEventIdentity(boolean wrongGroup) {
        // given
        UUID group = insertGroup();
        UUID member = UUID.randomUUID();
        UUID participation = insertParticipation(group, member, "MEMBER", "ACTIVE", "UNPAID", null);
        UUID eventGroup = wrongGroup ? insertGroup() : group;
        UUID eventMember = wrongGroup ? member : UUID.randomUUID();

        // when / then
        assertDatabaseFailure(
                "23503",
                "gb_participation_event",
                () -> jdbc.update("""
                    INSERT INTO gb_participation_event
                    (id, participation_id, group_id, member_id, event_type, to_status, to_payment_state,
                     occurred_at, recorded_at, actor_type)
                    VALUES (?, ?, ?, ?, 'HOST_JOINED', 'ACTIVE', 'UNPAID', now(), now(), 'DOMAIN_EVENT')
                    """, UUID.randomUUID(), participation, eventGroup, eventMember));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "id = gen_random_uuid()", "group_id = gen_random_uuid()", "member_id = gen_random_uuid()",
                "joined_post_id = gen_random_uuid()", "role = 'HOST'", "created_at = created_at + interval '1 second'"
            })
    @DisplayName("참여의 불변 칸 변경은 트리거가 거절한다")
    void rejectsParticipationImmutableChanges(String assignment) {
        // given
        UUID group = insertGroup();
        UUID participation = insertParticipation(group, UUID.randomUUID(), "MEMBER", "ACTIVE", "UNPAID", null);

        // when / then
        assertDatabaseFailure(
                "P0001",
                "gb_participation",
                () -> jdbc.update("UPDATE gb_participation SET " + assignment + " WHERE id = ?", participation));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "id = gen_random_uuid()",
                "type = 'DELIVERY'",
                "host_member_id = gen_random_uuid()",
                "post_id = NULL",
                "created_at = created_at + interval '1 second'"
            })
    @DisplayName("그룹의 불변 칸 변경은 트리거가 거절한다")
    void rejectsGroupImmutableChanges(String assignment) {
        // given
        UUID group = insertGroup();

        // when / then
        assertDatabaseFailure(
                "P0001",
                "gb_group_buy",
                () -> jdbc.update("UPDATE gb_group_buy SET " + assignment + " WHERE id = ?", group));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "status = 'ACTIVE', end_reason = NULL",
                "payment_state = 'PAID'",
                "end_reason = 'EXPELLED'",
                "version = version + 1",
                "status = status"
            })
    @DisplayName("종료된 참여는 되살리기와 버전 변경과 같은 값의 수정도 거절한다")
    void rejectsEndedParticipationUpdates(String assignment) {
        // given
        UUID participation = insertParticipation(insertGroup(), UUID.randomUUID(), "MEMBER", "ENDED", "UNPAID", "LEFT");

        // when / then
        assertDatabaseFailure(
                "P0001",
                "gb_participation",
                () -> jdbc.update("UPDATE gb_participation SET " + assignment + " WHERE id = ?", participation));
    }

    @ParameterizedTest
    @ValueSource(strings = {"status = 'ACTIVE'", "version = version + 1", "status = status"})
    @DisplayName("해산된 그룹은 되살리기와 버전 변경과 같은 값의 수정도 거절한다")
    void rejectsDissolvedGroupUpdates(String assignment) {
        // given
        UUID group = insertGroup();
        jdbc.update("UPDATE gb_group_buy SET status = 'DISSOLVED' WHERE id = ?", group);

        // when / then
        assertDatabaseFailure(
                "P0001",
                "gb_group_buy",
                () -> jdbc.update("UPDATE gb_group_buy SET " + assignment + " WHERE id = ?", group));
    }

    @Test
    @DisplayName("활성 참여는 불변 칸을 유지하고 사유와 버전을 설정하며 종료할 수 있다")
    void allowsEndingActiveParticipation() {
        // given
        UUID participation = insertParticipation(insertGroup(), UUID.randomUUID(), "MEMBER", "ACTIVE", "UNPAID", null);

        // when
        int updated = jdbc.update("""
            UPDATE gb_participation SET status = 'ENDED', end_reason = 'LEFT', version = version + 1,
                id = id, group_id = group_id, member_id = member_id, joined_post_id = joined_post_id,
                role = role, created_at = created_at WHERE id = ?
            """, participation);

        // then
        assertThat(updated).isEqualTo(1);
        var row = jdbc.queryForMap("SELECT * FROM gb_participation WHERE id = ?", participation);
        assertThat(row.get("status")).isEqualTo("ENDED");
        assertThat(row.get("end_reason")).isEqualTo("LEFT");
        assertThat(row.get("version")).isEqualTo(1L);
    }

    @Test
    @DisplayName("활성 그룹은 불변 칸을 유지하고 버전을 올리며 해산할 수 있다")
    void allowsDissolvingActiveGroup() {
        // given
        UUID group = insertGroup();

        // when
        int updated = jdbc.update("""
            UPDATE gb_group_buy SET status = 'DISSOLVED', version = version + 1,
                id = id, type = type, host_member_id = host_member_id, post_id = post_id, created_at = created_at
            WHERE id = ?
            """, group);

        // then
        assertThat(updated).isEqualTo(1);
        var row = jdbc.queryForMap("SELECT * FROM gb_group_buy WHERE id = ?", group);
        assertThat(row.get("status")).isEqualTo("DISSOLVED");
        assertThat(row.get("version")).isEqualTo(1L);
    }

    @Test
    @DisplayName("같은 그룹 식별자의 신규 객체 저장은 기존 그룹을 덮어쓰지 않고 실패한다")
    void rejectsDuplicateNewGroupId() {
        // given
        GroupId id = new GroupId(UUID.randomUUID());
        MemberId host = new MemberId(UUID.randomUUID());
        PostId post = PostId.newId();
        Instant now = Instant.now();
        GroupBuy original = GroupBuy.createForPost(id, GroupType.GROUP_BUY, host, post, now);
        transactions.executeWithoutResult(status -> groups.save(original));
        GroupBuy duplicate =
                GroupBuy.createForPost(id, GroupType.DELIVERY, new MemberId(UUID.randomUUID()), PostId.newId(), now);

        // when / then
        assertDatabaseFailure(
                "23505", "gb_group_buy", () -> transactions.executeWithoutResult(status -> groups.save(duplicate)));
        var row = jdbc.queryForMap("SELECT * FROM gb_group_buy WHERE id = ?", id.value());
        assertThat(row.get("type")).isEqualTo("GROUP_BUY");
        assertThat(row.get("host_member_id")).isEqualTo(host.value());
        assertThat(row.get("post_id")).isEqualTo(post.value());
        assertThat(original.version()).isZero();
        assertThat(duplicate.version()).isNull();
    }

    @Test
    @DisplayName("저장된 그룹은 버전으로 수정하고 오래된 버전의 덮어쓰기를 거절한다")
    void updatesGroupWithOptimisticLock() {
        // given
        UUID id = insertGroup();
        GroupBuy original = transactions.execute(
                status -> new GroupBuyMapper().toDomain(entityManager.find(GroupBuyJpaEntity.class, id)));
        GroupBuy dissolved = GroupBuy.reconstitute(
                original.id(),
                original.type(),
                original.hostId(),
                original.postId(),
                GroupStatus.DISSOLVED,
                original.createdAt(),
                original.version());

        // when
        transactions.executeWithoutResult(status -> groups.save(dissolved));

        // then
        assertThat(dissolved.version()).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT status FROM gb_group_buy WHERE id = ?", String.class, id))
                .isEqualTo("DISSOLVED");
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> groups.save(original)))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    @DisplayName("저장된 참여는 버전으로 수정하고 오래된 버전의 덮어쓰기를 거절한다")
    void updatesParticipationWithOptimisticLock() {
        // given
        UUID id = insertParticipation(insertGroup(), UUID.randomUUID(), "MEMBER", "ACTIVE", "UNPAID", null);
        Participation original = transactions.execute(
                status -> new ParticipationMapper().toDomain(entityManager.find(ParticipationJpaEntity.class, id)));
        Participation paid = Participation.reconstitute(
                original.id(),
                original.groupId(),
                original.memberId(),
                original.joinedPostId(),
                original.role(),
                original.status(),
                PaymentState.PAID,
                original.endReason(),
                original.createdAt(),
                original.version());

        // when
        transactions.executeWithoutResult(status -> participations.save(paid));

        // then
        assertThat(paid.version()).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT payment_state FROM gb_participation WHERE id = ?", String.class, id))
                .isEqualTo("PAID");
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> participations.save(original)))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    private RecruitmentPostCreated recruitment(PostType type) {
        return new RecruitmentPostCreated(
                PostId.newId(), new MemberId(UUID.randomUUID()), type, Instant.parse("2026-12-01T12:00:00.123456789Z"));
    }

    private void assertCounts(RecruitmentPostCreated event, long expected) {
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_group_buy WHERE post_id = ?",
                        Long.class,
                        event.postId().value()))
                .isEqualTo(expected);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation WHERE joined_post_id = ?",
                        Long.class,
                        event.postId().value()))
                .isEqualTo(expected);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM gb_participation_event WHERE post_id = ?",
                        Long.class,
                        event.postId().value()))
                .isEqualTo(expected);
    }

    private UUID insertGroup() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO gb_group_buy (id, type, host_member_id, post_id, status, created_at, version)
            VALUES (?, 'GROUP_BUY', ?, ?, 'ACTIVE', now(), 0)
            """, id, UUID.randomUUID(), UUID.randomUUID());
        return id;
    }

    private UUID insertParticipation(
            UUID group, UUID member, String role, String status, String payment, String endReason) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO gb_participation (id, group_id, member_id, role, status, payment_state, end_reason, created_at, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, now(), 0)
            """, id, group, member, role, status, payment, endReason);
        return id;
    }

    private void assertDatabaseFailure(String sqlState, String table, Runnable action) {
        assertThatThrownBy(action::run).satisfies(exception -> {
            Throwable cause = exception;
            while (cause != null && !(cause instanceof SQLException)) {
                cause = cause.getCause();
            }
            assertThat(cause).isInstanceOf(SQLException.class);
            assertThat(((SQLException) cause).getSQLState()).isEqualTo(sqlState);
            if (table != null) {
                assertThat(cause.getMessage()).contains(table);
            }
        });
    }
}
