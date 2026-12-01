package com.mogu.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageType;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.WithLoginMember;
import com.mogu.common.event.ChatMessageReportDismissed;
import com.mogu.common.event.ChatMessageReportUpheld;
import com.mogu.common.event.ChatMessageReported;
import com.mogu.common.groupbuy.GroupId;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@Testcontainers
@WithLoginMember("00000000-0000-7000-8000-000000000039")
class ChatMessageReportIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private static final MemberId OWNER = MemberId.from("00000000-0000-7000-8000-000000000039");
    private final ChatRoomService rooms;
    private final ChatMessageService messages;
    private final ChatReportQueryService query;
    private final ChatRepository repository;
    private final ApplicationEventPublisher publisher;
    private final EntityManagerFactory entityManagerFactory;
    private final JdbcTemplate jdbc;
    private final MockMvc mvc;
    private final TransactionTemplate transaction;
    private GroupId groupId;
    private UUID roomId;
    private ChatMessageResult message;
    private MemberId first;
    private MemberId second;

    @Autowired
    ChatMessageReportIntegrationTest(
            ChatRoomService rooms,
            ChatMessageService messages,
            ChatReportQueryService query,
            ChatRepository repository,
            ApplicationEventPublisher publisher,
            JdbcTemplate jdbc,
            MockMvc mvc,
            PlatformTransactionManager transactionManager,
            EntityManagerFactory entityManagerFactory) {
        this.entityManagerFactory = entityManagerFactory;
        this.rooms = rooms;
        this.messages = messages;
        this.query = query;
        this.repository = repository;
        this.publisher = publisher;
        this.jdbc = jdbc;
        this.mvc = mvc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        groupId = new GroupId(UUID.randomUUID());
        rooms.openRoom(groupId);
        roomId = jdbc.queryForObject("select id from chat_room where group_id = ?", UUID.class, groupId.value());
        first = new MemberId(UUID.randomUUID());
        second = new MemberId(UUID.randomUUID());
        for (MemberId member : List.of(OWNER, first, second)) rooms.addMember(groupId, member);
        message = messages.send(roomId, OWNER, UUID.randomUUID(), "원문 증거").message();
    }

    @Test
    @DisplayName("신고 한 건은 신고자에게만 안내 문구를 보여 주고 메타데이터와 원문을 보존한다")
    void singleReportHidesOnlyForReporterAndPreservesOriginal() {
        // given / when
        publish(reported(UUID.randomUUID(), first));
        // then
        assertVisible(first, true);
        assertVisible(second, false);
        assertVisible(OWNER, false);
        assertGlobal(false);
        var hidden = read(first);
        assertThat(hidden.id()).isEqualTo(message.id());
        assertThat(hidden.seq()).isEqualTo(message.seq());
        assertThat(hidden.senderId()).isEqualTo(message.senderId());
        assertThat(hidden.type()).isEqualTo(message.type());
        assertThat(hidden.sentAt()).isEqualTo(message.sentAt());
        assertThat(jdbc.queryForObject("select content from chat_message where id = ?", String.class, message.id()))
                .isEqualTo("원문 증거");
    }

    @Test
    @DisplayName("서로 다른 두 신고자는 모든 참여자의 화면에서 메시지를 숨긴다")
    void distinctReportersHideForEveryone() {
        // given
        publish(reported(UUID.randomUUID(), first));
        // when
        publish(reported(UUID.randomUUID(), second));
        // then
        assertGlobal(true);
        for (MemberId member : List.of(OWNER, first, second)) assertVisible(member, true);
    }

    @Test
    @DisplayName("같은 신고자의 서로 다른 신고 두 건은 한 명으로 센다")
    void duplicateReporterDoesNotHideGlobally() {
        // given / when
        publish(reported(UUID.randomUUID(), first), reported(UUID.randomUUID(), first));
        // then
        assertThat(reportCount()).isEqualTo(2);
        assertGlobal(false);
        assertVisible(first, true);
        assertVisible(second, false);
    }

    @Test
    @DisplayName("두 신고 중 하나가 기각되면 전체와 기각된 신고자의 숨김을 푼다")
    void dismissalRestoresVisibilityExceptRemainingReporter() {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first), reported(UUID.randomUUID(), second));
        assertGlobal(true);
        // when
        publish(new ChatMessageReportDismissed(reportId, message.id(), first));
        // then
        assertGlobal(false);
        assertVisible(first, false);
        assertVisible(second, true);
        assertVisible(OWNER, false);
    }

    @Test
    @DisplayName("위반 확인 한 건이 있으면 다른 신고의 기각 뒤에도 전체 숨김을 유지한다")
    void upheldReportKeepsGlobalHideAfterOtherDismissal() {
        // given
        UUID upheld = UUID.randomUUID();
        UUID dismissed = UUID.randomUUID();
        publish(reported(upheld, first), reported(dismissed, second));
        // when
        publish(
                new ChatMessageReportUpheld(upheld, message.id(), first),
                new ChatMessageReportDismissed(dismissed, message.id(), second));
        // then
        assertGlobal(true);
        for (MemberId member : List.of(OWNER, first, second)) assertVisible(member, true);
    }

    @Test
    @DisplayName("같은 접수 이벤트를 반복해도 신고 행과 저장 시각은 그대로다")
    void repeatedReportIsIdempotent() {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first));
        var original = reportRow(reportId);
        // when
        publish(reported(reportId, first));
        // then
        assertThat(reportCount()).isEqualTo(1);
        assertThat(reportRow(reportId)).isEqualTo(original);
        assertGlobal(false);
        assertVisible(first, true);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("첫 최종 상태와 시각은 반복 또는 반대 종료 이벤트로 바뀌지 않는다")
    void firstTerminalStateWins(boolean upheld) {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first));
        Object terminal = upheld
                ? new ChatMessageReportUpheld(reportId, message.id(), first)
                : new ChatMessageReportDismissed(reportId, message.id(), first);
        publish(terminal);
        var original = reportRow(reportId);
        // when
        publish(
                terminal,
                upheld
                        ? new ChatMessageReportDismissed(reportId, message.id(), first)
                        : new ChatMessageReportUpheld(reportId, message.id(), first));
        // then
        assertThat(reportRow(reportId)).isEqualTo(original);
        assertStatus(reportId, upheld ? "UPHELD" : "DISMISSED");
        assertGlobal(upheld);
        assertVisible(first, upheld);
    }

    @Test
    @DisplayName("없는 메시지의 이벤트 세 종류는 발행 트랜잭션을 커밋하고 신고를 만들지 않는다")
    void missingMessagesDoNotFailPublisherTransaction() {
        // given
        UUID missing = UUID.randomUUID();
        UUID newGroup = UUID.randomUUID();
        // when
        transaction.executeWithoutResult(status -> {
            rooms.openRoom(new GroupId(newGroup));
            publisher.publishEvent(new ChatMessageReported(UUID.randomUUID(), missing, first));
            publisher.publishEvent(new ChatMessageReportDismissed(UUID.randomUUID(), missing, first));
            publisher.publishEvent(new ChatMessageReportUpheld(UUID.randomUUID(), missing, first));
        });
        // then
        assertThat(jdbc.queryForObject("select count(*) from chat_room where group_id = ?", Long.class, newGroup))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_message_report where message_id = ?", Long.class, missing))
                .isZero();
        assertThat(reportCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("접수 전에 온 종료는 최종 상태 행을 만들고 늦은 접수는 무시한다")
    void terminalBeforeReportedIsPreserved(boolean upheld) {
        // given
        UUID reportId = UUID.randomUUID();
        // when
        publish(
                upheld
                        ? new ChatMessageReportUpheld(reportId, message.id(), first)
                        : new ChatMessageReportDismissed(reportId, message.id(), first));
        var original = reportRow(reportId);
        publish(reported(reportId, first));
        // then
        assertThat(reportCount()).isEqualTo(1);
        assertThat(reportRow(reportId)).isEqualTo(original);
        assertStatus(reportId, upheld ? "UPHELD" : "DISMISSED");
        assertGlobal(upheld);
        assertVisible(first, upheld);
    }

    @Test
    @DisplayName("한 트랜잭션의 여러 신고 접수와 종료는 순서대로 숨김 상태에 반영된다")
    void multipleEventsInOneTransactionPreserveChanges() {
        // given
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        // when
        transaction.executeWithoutResult(status -> {
            publisher.publishEvent(reported(firstId, first));
            assertGlobal(false);
            publisher.publishEvent(reported(secondId, second));
            assertVisible(OWNER, true);
            publisher.publishEvent(new ChatMessageReportDismissed(firstId, message.id(), first));
            assertVisible(OWNER, false);
            publisher.publishEvent(new ChatMessageReportUpheld(secondId, message.id(), second));
            assertVisible(OWNER, true);
        });
        // then
        assertGlobal(true);
        assertStatus(firstId, "DISMISSED");
        assertStatus(secondId, "UPHELD");
    }

    @Test
    @DisplayName("서로 다른 신고자의 동시 접수도 두 명으로 계산해 전체 숨김한다")
    void concurrentReportsHideGlobally() throws Exception {
        // given
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream()
                    .map(reporter -> executor.submit(() -> {
                        transaction.executeWithoutResult(status -> {
                            ready.countDown();
                            await(start);
                            publisher.publishEvent(reported(UUID.randomUUID(), reporter));
                        });
                    }))
                    .toList();
            // when
            try {
                assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            for (var future : futures) future.get(30, TimeUnit.SECONDS);
        }
        // then
        assertThat(reportCount()).isEqualTo(2);
        assertGlobal(true);
        assertVisible(OWNER, true);
    }

    @Test
    @DisplayName("이벤트 발행 트랜잭션이 롤백되면 신고와 전체 숨김도 롤백된다")
    void publisherRollbackRollsBackReportsAndHiddenFlag() {
        // given / when
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    publisher.publishEvent(new ChatMessageReportUpheld(UUID.randomUUID(), message.id(), first));
                    assertVisible(OWNER, true);
                    throw new IllegalStateException("publisher rollback");
                }))
                .isInstanceOf(IllegalStateException.class);
        // then
        assertThat(reportCount()).isZero();
        assertGlobal(false);
        assertVisible(first, false);
    }

    @Test
    @DisplayName("신고 식별자의 메시지나 신고자가 다르면 기존 행과 숨김을 바꾸지 않는다")
    void inconsistentEventIsIgnored() {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first));
        var original = reportRow(reportId);
        var other = messages.send(roomId, OWNER, UUID.randomUUID(), "다른 메시지").message();
        // when
        publish(
                new ChatMessageReportUpheld(reportId, message.id(), second),
                new ChatMessageReportUpheld(reportId, other.id(), first));
        // then
        assertThat(reportRow(reportId)).isEqualTo(original);
        assertThat(reportCount()).isEqualTo(1);
        assertGlobal(false);
        assertThat(jdbc.queryForObject(
                        "select hidden_for_all from chat_message where id = ?", Boolean.class, other.id()))
                .isFalse();
    }

    @Test
    @DisplayName("먼저 읽은 메시지와 신고도 다른 트랜잭션 커밋 후 잠금 조회에서 갱신한다")
    void staleManagedMessageAndReportAreRefreshed() throws Exception {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first));
        try (var executor = Executors.newSingleThreadExecutor()) {
            // when
            transaction.executeWithoutResult(status -> {
                assertThat(repository.findMessage(message.id()).orElseThrow().hiddenForAll())
                        .isFalse();
                repository.findReports(message.id());
                var future = executor.submit(() -> publish(new ChatMessageReportUpheld(reportId, message.id(), first)));
                try {
                    future.get(20, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new AssertionError(exception);
                }
                publisher.publishEvent(new ChatMessageReportDismissed(reportId, message.id(), first));
            });
        }
        // then
        assertStatus(reportId, "UPHELD");
        assertGlobal(true);
    }

    @Test
    @DisplayName("신고 가능 결과는 숨김 여부와 관계없이 원문과 계약의 모든 필드를 반환한다")
    void reportableContainsOriginalEvidence() {
        // given
        publish(new ChatMessageReportUpheld(UUID.randomUUID(), message.id(), first));
        // when
        var result = query.findReportableMessage(message.id(), OWNER);
        // then
        assertThat(result)
                .isEqualTo(new ReportableMessageResult.Reportable(
                        message.id(), OWNER, groupId, ChatMessageType.TEXT, "원문 증거", List.of(), message.sentAt()));
    }

    @Test
    @DisplayName("없는 메시지는 참여 여부보다 먼저 메시지 없음으로 반환한다")
    void missingMessageReturnsNotFoundBeforeMembershipCheck() {
        // given / when
        var result = query.findReportableMessage(UUID.randomUUID(), new MemberId(UUID.randomUUID()));
        // then
        assertThat(result).isEqualTo(new ReportableMessageResult.MessageNotFound());
    }

    @Test
    @DisplayName("미참여 회원과 그룹을 떠난 회원은 현재 참여자가 아님으로 반환한다")
    void absentAndDepartedMembersCannotReport() {
        // given
        rooms.removeMember(groupId, first);
        // when / then
        for (MemberId member : List.of(first, new MemberId(UUID.randomUUID()))) {
            assertThat(query.findReportableMessage(message.id(), member))
                    .isEqualTo(new ReportableMessageResult.NotRoomMember());
        }
    }

    @Test
    @DisplayName("다시 참여한 회원에게는 참여 경계 이하 메시지의 존재를 숨긴다")
    void rejoinedMemberCannotReportEarlierMessage() {
        // given
        rooms.removeMember(groupId, first);
        rooms.addMember(groupId, first);
        var newer = messages.send(roomId, OWNER, UUID.randomUUID(), "새 메시지").message();
        // when / then
        assertThat(query.findReportableMessage(message.id(), first))
                .isEqualTo(new ReportableMessageResult.MessageNotFound());
        assertThat(query.findReportableMessage(newer.id(), first))
                .isInstanceOf(ReportableMessageResult.Reportable.class);
    }

    @Test
    @DisplayName("시스템 메시지는 참여와 가시 범위 확인 후 시스템 메시지로 반환한다")
    void systemMessageChecksMembershipAndVisibilityFirst() {
        // given
        UUID systemId = UUID.randomUUID();
        transaction.executeWithoutResult(status -> {
            var room = repository.findLockedRoom(roomId).orElseThrow();
            repository.insertMessage(new ChatMessage(
                    systemId,
                    roomId,
                    room.nextSeq(),
                    null,
                    ChatMessageType.SYSTEM,
                    "시스템 안내",
                    null,
                    Instant.now().truncatedTo(ChronoUnit.MICROS),
                    false));
            repository.updateRoom(room);
        });
        // when / then
        assertThat(query.findReportableMessage(systemId, first)).isEqualTo(new ReportableMessageResult.SystemMessage());
        rooms.removeMember(groupId, first);
        assertThat(query.findReportableMessage(systemId, first)).isEqualTo(new ReportableMessageResult.NotRoomMember());
        rooms.addMember(groupId, first);
        assertThat(query.findReportableMessage(systemId, first))
                .isEqualTo(new ReportableMessageResult.MessageNotFound());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("조회와 멱등 재전송 API는 숨김 JSON을 적용하고 새 전송은 숨기지 않는다")
    void apiReadsAndRetriesUseVisibilityRules(boolean globallyHidden) throws Exception {
        // given
        String path = "/api/chat/rooms/" + roomId + "/messages";
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hidden").value(false))
                .andExpect(jsonPath("$[0].content").value("원문 증거"));
        publish(
                globallyHidden
                        ? new ChatMessageReportUpheld(UUID.randomUUID(), message.id(), first)
                        : reported(UUID.randomUUID(), OWNER));
        // when / then
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hidden").value(true))
                .andExpect(jsonPath("$[0].content").value("신고된 메시지입니다"));
        mvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientMessageKey\":\"" + message.clientMessageKey() + "\",\"content\":\"retry\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hidden").value(true))
                .andExpect(jsonPath("$.content").value("신고된 메시지입니다"));
        mvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientMessageKey\":\"" + UUID.randomUUID() + "\",\"content\":\"새 메시지\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hidden").value(false))
                .andExpect(jsonPath("$.content").value("새 메시지"));
    }

    @Test
    @DisplayName("신고 생성 및 종료 시각은 마이크로초로 저장한다")
    void reportTimestampsUseMicroseconds() {
        // given
        UUID reportId = UUID.randomUUID();
        publish(reported(reportId, first));
        Instant created = reportTime(reportId, "created_at");
        // when
        publish(new ChatMessageReportDismissed(reportId, message.id(), first));
        // then
        assertThat(reportTime(reportId, "created_at")).isEqualTo(created);
        for (String column : List.of("created_at", "updated_at")) {
            Instant actual = reportTime(reportId, column);
            assertThat(actual).isEqualTo(actual.truncatedTo(ChronoUnit.MICROS));
        }
    }

    @Test
    @DisplayName("메시지 목록의 개인 숨김은 메시지 수와 관계없이 한 번에 조회한다")
    void messageListBatchesPersonalVisibilityLookup() {
        // given
        publish(reported(UUID.randomUUID(), first));
        for (int i = 0; i < 8; i++) messages.send(roomId, OWNER, UUID.randomUUID(), "추가 메시지");
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            // when
            var result = messages.getMessages(roomId, first, null, null, 100);
            // then
            assertThat(result).hasSize(9);
            assertThat(result.getFirst().hidden()).isTrue();
            assertThat(result.subList(1, result.size())).allMatch(item -> !item.hidden());
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
        } finally {
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }

    private ChatMessageReported reported(UUID reportId, MemberId reporter) {
        return new ChatMessageReported(reportId, message.id(), reporter);
    }

    private void publish(Object... events) {
        transaction.executeWithoutResult(status -> {
            for (Object event : events) publisher.publishEvent(event);
        });
    }

    private ChatMessageResult read(MemberId member) {
        return messages.getMessages(roomId, member, null, null, 100).getFirst();
    }

    private void assertVisible(MemberId member, boolean hidden) {
        var actual = read(member);
        assertThat(actual.hidden()).isEqualTo(hidden);
        assertThat(actual.content()).isEqualTo(hidden ? "신고된 메시지입니다" : "원문 증거");
    }

    private void assertGlobal(boolean hidden) {
        assertThat(jdbc.queryForObject(
                        "select hidden_for_all from chat_message where id = ?", Boolean.class, message.id()))
                .isEqualTo(hidden);
    }

    private long reportCount() {
        return jdbc.queryForObject(
                "select count(*) from chat_message_report where message_id = ?", Long.class, message.id());
    }

    private void assertStatus(UUID reportId, String status) {
        assertThat(reportRow(reportId).get("status")).isEqualTo(status);
    }

    private java.util.Map<String, Object> reportRow(UUID reportId) {
        return jdbc.queryForMap("select * from chat_message_report where report_id = ?", reportId);
    }

    private Instant reportTime(UUID reportId, String column) {
        return jdbc.queryForObject(
                "select " + column + " from chat_message_report where report_id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(),
                reportId);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) throw new AssertionError("Barrier timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
