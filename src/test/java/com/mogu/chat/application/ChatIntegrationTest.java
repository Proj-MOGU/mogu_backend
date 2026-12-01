package com.mogu.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.WithLoginMember;
import com.mogu.common.error.BusinessException;
import com.mogu.common.groupbuy.GroupId;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@Testcontainers
@WithLoginMember("00000000-0000-7000-8000-000000000039")
class ChatIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private static final MemberId OWNER = MemberId.from("00000000-0000-7000-8000-000000000039");
    private final ChatRoomService rooms;
    private final ChatMessageService messages;
    private final ChatRepository repository;
    private final JdbcTemplate jdbc;
    private final MockMvc mvc;
    private final TransactionTemplate transaction;
    private final JsonMapper json = JsonMapper.builder().build();
    private UUID groupId;
    private UUID roomId;

    @Autowired
    ChatIntegrationTest(
            ChatRoomService rooms,
            ChatMessageService messages,
            ChatRepository repository,
            JdbcTemplate jdbc,
            MockMvc mvc,
            PlatformTransactionManager transactionManager) {
        this.rooms = rooms;
        this.messages = messages;
        this.repository = repository;
        this.jdbc = jdbc;
        this.mvc = mvc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        groupId = UUID.randomUUID();
        rooms.openRoom(new GroupId(groupId));
        roomId = roomIdFor(groupId);
        rooms.addMember(new GroupId(groupId), OWNER);
    }

    @Test
    @DisplayName("동시에 다른 키로 보낸 10개 메시지는 빈틈 없는 순서 번호를 가진다")
    void concurrentDistinctKeysAllocateContinuousSequences() throws Exception {
        // given / when
        List<SendMessageResult> results = concurrently(10, i -> () -> send(OWNER, UUID.randomUUID(), "message " + i));
        // then
        assertThat(results).allMatch(SendMessageResult::created);
        assertThat(results.stream()
                        .map(result -> result.message().seq())
                        .sorted()
                        .toList())
                .containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L);
        assertThat(lastSeq()).isEqualTo(10);
        assertThat(messageCount()).isEqualTo(10);
    }

    @Test
    @DisplayName("같은 키의 재전송은 같은 메시지와 200을 반환한다")
    void duplicateKeyReturnsSameMessageWithOk() throws Exception {
        // given
        UUID key = UUID.randomUUID();
        JsonNode first = body(postMessage(key, "original").andExpect(status().isCreated()));
        // when
        JsonNode second = body(postMessage(key, "changed").andExpect(status().isOk()));
        // then
        assertThat(second).isEqualTo(first);
        assertThat(second.path("senderId").asText()).isEqualTo(OWNER.toString());
        assertThat(second.path("type").asText()).isEqualTo("TEXT");
        assertThat(second.path("content").asText()).isEqualTo("original");
        assertThat(messageCount()).isEqualTo(1);
        assertThat(lastSeq()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 키로 동시에 전송해도 메시지 1건만 저장한다")
    void concurrentDuplicateKeyInsertsOnlyOnce() throws Exception {
        // given
        UUID key = UUID.randomUUID();
        // when
        var results = concurrently(10, i -> () -> send(OWNER, key, "same"));
        // then
        assertThat(results.stream().filter(SendMessageResult::created).count()).isEqualTo(1);
        assertThat(results.stream()
                        .map(result -> result.message().id())
                        .distinct()
                        .count())
                .isEqualTo(1);
        assertThat(messageCount()).isEqualTo(1);
        assertThat(lastSeq()).isEqualTo(1);
    }

    @Test
    @DisplayName("서로 다른 회원이 같은 키로 보내면 각각 저장한다")
    void sameKeyFromDifferentMembersCreatesSeparateMessages() {
        // given
        var other = new MemberId(UUID.randomUUID());
        rooms.addMember(new GroupId(groupId), other);
        UUID key = UUID.randomUUID();
        // when
        var first = send(OWNER, key, "owner");
        var second = send(other, key, "other");
        // then
        assertThat(first.created()).isTrue();
        assertThat(second.created()).isTrue();
        assertThat(second.message().id()).isNotEqualTo(first.message().id());
        assertThat(messageCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("참여자가 아닌 회원의 보내기와 조회를 모두 거절한다")
    void nonMemberCannotSendOrRead() throws Exception {
        // given
        UUID anotherGroup = UUID.randomUUID();
        rooms.openRoom(new GroupId(anotherGroup));
        UUID anotherRoom = roomIdFor(anotherGroup);
        // when / then
        assertForbidden(anotherRoom);
    }

    @Test
    @DisplayName("떠난 회원은 이전 메시지 조회와 같은 키 재전송도 할 수 없다")
    void departedMemberCannotReadOrRetry() throws Exception {
        // given
        UUID key = UUID.randomUUID();
        send(OWNER, key, "before leaving");
        rooms.removeMember(new GroupId(groupId), OWNER);
        // when / then
        assertForbidden(roomId);
        postMessage(key, "retry")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CHAT_NOT_ROOM_MEMBER"));
    }

    @Test
    @DisplayName("다시 참여하면 새 참여 구간 이후 메시지만 모든 조회 방향에서 보인다")
    void rejoinedMemberSeesOnlyNewInterval() throws Exception {
        // given
        var other = new MemberId(UUID.randomUUID());
        rooms.addMember(new GroupId(groupId), other);
        send(OWNER, UUID.randomUUID(), "old");
        rooms.removeMember(new GroupId(groupId), OWNER);
        send(other, UUID.randomUUID(), "while away");
        rooms.addMember(new GroupId(groupId), OWNER);
        send(other, UUID.randomUUID(), "after rejoining");
        // when / then
        assertVisibleSequences(3L);
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_room_member where room_id = ? and member_id = ?",
                        Long.class,
                        roomId,
                        OWNER.value()))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "select first_visible_seq from chat_room_member where room_id = ? and member_id = ? and"
                                + " left_at is null",
                        Long.class,
                        roomId,
                        OWNER.value()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("처음 참여할 때도 참여 전 메시지를 볼 수 없다")
    void firstJoinHidesEarlierMessages() throws Exception {
        // given
        UUID freshGroup = UUID.randomUUID();
        var other = new MemberId(UUID.randomUUID());
        rooms.openRoom(new GroupId(freshGroup));
        UUID freshRoom = roomIdFor(freshGroup);
        rooms.addMember(new GroupId(freshGroup), other);
        messages.send(freshRoom, other, UUID.randomUUID(), "earlier");
        rooms.addMember(new GroupId(freshGroup), OWNER);
        messages.send(freshRoom, other, UUID.randomUUID(), "visible");
        roomId = freshRoom;
        // when / then
        assertVisibleSequences(2L);
    }

    @Test
    @DisplayName("종료된 방은 신규 전송과 참여를 막고 남은 참여자의 조회와 재전송을 허용한다")
    void closedRoomAllowsReadsAndRetriesButNoNewSendsOrJoins() throws Exception {
        // given
        UUID key = UUID.randomUUID();
        JsonNode saved = body(postMessage(key, "saved").andExpect(status().isCreated()));
        rooms.closeRoom(new GroupId(groupId));
        var other = new MemberId(UUID.randomUUID());
        // when
        rooms.addMember(new GroupId(groupId), other);
        // then
        postMessage(UUID.randomUUID(), "new")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_CLOSED"));
        assertThat(body(postMessage(key, "retry").andExpect(status().isOk()))).isEqualTo(saved);
        assertVisibleSequences(1L);
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_room_member where room_id = ? and member_id = ?",
                        Long.class,
                        roomId,
                        other.value()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_room_member where room_id = ? and left_at is null",
                        Long.class,
                        roomId))
                .isEqualTo(1);
        assertThat(lastSeq()).isEqualTo(1);
    }

    @Test
    @DisplayName("없는 방의 보내기와 조회는 채팅방 없음 오류를 반환한다")
    void missingRoomReturnsNotFound() throws Exception {
        // given
        roomId = UUID.randomUUID();
        // when / then
        postMessage(UUID.randomUUID(), "missing")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
        mvc.perform(get(messagePath()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }

    @Test
    @DisplayName("이후 이전 최신 조회는 지정 개수를 선택하고 오름차순으로 반환한다")
    void paginationReturnsOrderedBoundedRanges() throws Exception {
        // given
        for (int i = 1; i <= 6; i++) send(OWNER, UUID.randomUUID(), "message " + i);
        // when / then
        assertThat(sequences(body(
                        mvc.perform(get(messagePath()).param("afterSeq", "2").param("size", "2"))
                                .andExpect(status().isOk()))))
                .containsExactly(3L, 4L);
        assertThat(sequences(body(
                        mvc.perform(get(messagePath()).param("beforeSeq", "5").param("size", "2"))
                                .andExpect(status().isOk()))))
                .containsExactly(3L, 4L);
        assertThat(sequences(
                        body(mvc.perform(get(messagePath()).param("size", "2")).andExpect(status().isOk()))))
                .containsExactly(5L, 6L);
        assertThat(sequences(body(
                        mvc.perform(get(messagePath()).param("afterSeq", "6")).andExpect(status().isOk()))))
                .isEmpty();
        assertThat(sequences(body(
                        mvc.perform(get(messagePath()).param("beforeSeq", "1")).andExpect(status().isOk()))))
                .isEmpty();
    }

    @Test
    @DisplayName("기본 조회는 최신 50건을 반환한다")
    void defaultPageSizeIsFifty() throws Exception {
        // given
        for (int i = 1; i <= 55; i++) send(OWNER, UUID.randomUUID(), "message " + i);
        // when
        var actual = sequences(body(mvc.perform(get(messagePath())).andExpect(status().isOk())));
        // then
        assertThat(actual).hasSize(50);
        assertThat(actual.getFirst()).isEqualTo(6);
        assertThat(actual.getLast()).isEqualTo(55);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    @DisplayName("조회 개수가 허용 범위를 벗어나면 입력 오류다")
    void invalidSizeReturnsBadRequest(int size) throws Exception {
        // given / when / then
        mvc.perform(get(messagePath()).param("size", Integer.toString(size)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    @DisplayName("조회 개수의 최솟값과 최댓값을 허용한다")
    void sizeBoundariesAreAccepted(int size) throws Exception {
        // given
        for (int i = 1; i <= 101; i++) send(OWNER, UUID.randomUUID(), "message " + i);
        // when
        var actual = sequences(body(mvc.perform(get(messagePath()).param("size", Integer.toString(size)))
                .andExpect(status().isOk())));
        // then
        assertThat(actual).hasSize(size).isSorted();
        assertThat(actual.getFirst()).isEqualTo(102L - size);
        assertThat(actual.getLast()).isEqualTo(101);
    }

    @Test
    @DisplayName("이후와 이전 순서를 함께 지정하면 조회 범위 오류다")
    void bothCursorsReturnInvalidRange() throws Exception {
        // given / when / then
        mvc.perform(get(messagePath()).param("afterSeq", "0").param("beforeSeq", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHAT_INVALID_MESSAGE_RANGE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\n"})
    @DisplayName("빈 내용과 공백뿐인 내용은 입력 오류다")
    void blankContentReturnsBadRequest(String content) throws Exception {
        // given / when / then
        postMessage(UUID.randomUUID(), content)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        assertThat(messageCount()).isZero();
    }

    @Test
    @DisplayName("1000자는 저장하고 1001자는 입력 오류로 거절한다")
    void contentLengthBoundariesAreEnforced() throws Exception {
        // given / when / then
        postMessage(UUID.randomUUID(), "가".repeat(1000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("가".repeat(1000)));
        postMessage(UUID.randomUUID(), "가".repeat(1001))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        assertThat(messageCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"content\":\"hello\"}",
                "{\"clientMessageKey\":\"00000000-0000-4000-8000-000000000039\"}",
                "{\"clientMessageKey\":\"bad\",\"content\":\"hello\"}",
                "{\"clientMessageKey\":null,\"content\":null}"
            })
    @DisplayName("필수값 누락과 잘못된 메시지 키는 입력 오류다")
    void missingOrMalformedInputReturnsBadRequest(String request) throws Exception {
        // given / when / then
        mvc.perform(post(messagePath()).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
    }

    @Test
    @DisplayName("내부 서비스의 반복 호출은 같은 행과 시각을 유지하며 없는 방은 무시한다")
    void lifecycleOperationsAreIdempotent() {
        // given
        UUID freshGroup = UUID.randomUUID();
        UUID absentGroup = UUID.randomUUID();
        // when
        rooms.closeRoom(new GroupId(absentGroup));
        rooms.addMember(new GroupId(absentGroup), OWNER);
        rooms.removeMember(new GroupId(absentGroup), OWNER);
        rooms.closeRoom(new GroupId(absentGroup));
        rooms.addMember(new GroupId(absentGroup), OWNER);
        rooms.removeMember(new GroupId(absentGroup), OWNER);
        rooms.openRoom(new GroupId(freshGroup));
        UUID freshRoom = roomIdFor(freshGroup);
        var opened = jdbc.queryForMap("select * from chat_room where id = ?", freshRoom);
        rooms.openRoom(new GroupId(freshGroup));
        // then
        assertThat(jdbc.queryForMap("select * from chat_room where id = ?", freshRoom))
                .isEqualTo(opened);
        rooms.addMember(new GroupId(freshGroup), OWNER);
        var joined = jdbc.queryForMap("select * from chat_room_member where room_id = ?", freshRoom);
        rooms.addMember(new GroupId(freshGroup), OWNER);
        assertThat(jdbc.queryForMap("select * from chat_room_member where room_id = ?", freshRoom))
                .isEqualTo(joined);
        rooms.removeMember(new GroupId(freshGroup), OWNER);
        var left = jdbc.queryForMap("select * from chat_room_member where room_id = ?", freshRoom);
        rooms.removeMember(new GroupId(freshGroup), OWNER);
        assertThat(jdbc.queryForMap("select * from chat_room_member where room_id = ?", freshRoom))
                .isEqualTo(left);
        rooms.closeRoom(new GroupId(freshGroup));
        var closed = jdbc.queryForMap("select * from chat_room where id = ?", freshRoom);
        rooms.closeRoom(new GroupId(freshGroup));
        rooms.openRoom(new GroupId(freshGroup));
        assertThat(jdbc.queryForMap("select * from chat_room where id = ?", freshRoom))
                .isEqualTo(closed);
        assertThat(jdbc.queryForObject("select count(*) from chat_room where group_id = ?", Long.class, absentGroup))
                .isZero();
    }

    @Test
    @DisplayName("같은 트랜잭션에서 내부 서비스를 연달아 불러도 변경을 보존한다")
    void lifecycleOperationsShareCallerTransaction() {
        // given
        UUID freshGroup = UUID.randomUUID();
        // when
        transaction.executeWithoutResult(status -> {
            rooms.openRoom(new GroupId(freshGroup));
            rooms.openRoom(new GroupId(freshGroup));
            rooms.addMember(new GroupId(freshGroup), OWNER);
            rooms.addMember(new GroupId(freshGroup), OWNER);
            UUID freshRoom = roomIdFor(freshGroup);
            messages.send(freshRoom, OWNER, UUID.randomUUID(), "first");
            messages.send(freshRoom, OWNER, UUID.randomUUID(), "second");
            rooms.removeMember(new GroupId(freshGroup), OWNER);
            rooms.removeMember(new GroupId(freshGroup), OWNER);
            rooms.addMember(new GroupId(freshGroup), OWNER);
            rooms.closeRoom(new GroupId(freshGroup));
            rooms.closeRoom(new GroupId(freshGroup));
        });
        // then
        UUID freshRoom = roomIdFor(freshGroup);
        assertThat(jdbc.queryForObject("select last_seq from chat_room where id = ?", Long.class, freshRoom))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select status from chat_room where id = ?", String.class, freshRoom))
                .isEqualTo("CLOSED");
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_room_member where room_id = ?", Long.class, freshRoom))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "select first_visible_seq from chat_room_member where room_id = ? and left_at is null",
                        Long.class,
                        freshRoom))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("내 방 목록은 활성 참여 구간만 포함하고 종료된 방도 포함한다")
    void roomListContainsOnlyActiveMemberships() throws Exception {
        // given
        UUID leftGroup = UUID.randomUUID();
        UUID unjoinedGroup = UUID.randomUUID();
        rooms.openRoom(new GroupId(leftGroup));
        rooms.addMember(new GroupId(leftGroup), OWNER);
        rooms.removeMember(new GroupId(leftGroup), OWNER);
        rooms.openRoom(new GroupId(unjoinedGroup));
        rooms.closeRoom(new GroupId(groupId));
        // when
        JsonNode response = body(mvc.perform(get("/api/chat/rooms")).andExpect(status().isOk()));
        // then
        List<String> ids = new ArrayList<>();
        response.forEach(item -> ids.add(item.path("roomId").asText()));
        assertThat(ids)
                .contains(roomId.toString())
                .doesNotContain(
                        roomIdFor(leftGroup).toString(),
                        roomIdFor(unjoinedGroup).toString());
        JsonNode item = null;
        for (JsonNode candidate : response)
            if (candidate.path("roomId").asText().equals(roomId.toString())) item = candidate;
        assertThat(item).isNotNull();
        assertThat(item.path("groupId").asText()).isEqualTo(groupId.toString());
        assertThat(item.path("status").asText()).isEqualTo("CLOSED");
        assertThat(item.path("lastSeq").asLong()).isZero();
    }

    @Test
    @DisplayName("먼저 읽은 방도 다른 트랜잭션의 종료를 잠금 뒤 새로 읽는다")
    void staleManagedRoomRefreshesClosedStatus() throws Exception {
        // given
        try (var executor = Executors.newSingleThreadExecutor()) {
            // when / then
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                        assertThat(repository.findRoom(roomId).orElseThrow().isOpen())
                                .isTrue();
                        await(executor.submit(() -> rooms.closeRoom(new GroupId(groupId))));
                        send(OWNER, UUID.randomUUID(), "must fail");
                    }))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            exception -> assertThat(exception.errorCode()).isEqualTo(ChatErrorCode.CHAT_ROOM_CLOSED));
        }
        assertThat(messageCount()).isZero();
    }

    @Test
    @DisplayName("먼저 읽은 방의 순서 번호도 잠금 뒤 새로 읽어 다음 번호를 배정한다")
    void staleManagedRoomRefreshesSequence() throws Exception {
        // given
        try (var executor = Executors.newSingleThreadExecutor()) {
            // when
            transaction.executeWithoutResult(status -> {
                assertThat(repository.findRoom(roomId).orElseThrow().lastSeq()).isZero();
                await(executor.submit(() -> send(OWNER, UUID.randomUUID(), "other transaction")));
                assertThat(send(OWNER, UUID.randomUUID(), "current transaction")
                                .message()
                                .seq())
                        .isEqualTo(2);
            });
        }
        // then
        assertThat(lastSeq()).isEqualTo(2);
        assertThat(messageCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("동시 방 생성과 참여 추가는 행을 중복 생성하지 않는다")
    void concurrentLifecycleCallsAreIdempotent() throws Exception {
        // given
        UUID freshGroup = UUID.randomUUID();
        // when
        concurrently(10, i -> () -> {
            rooms.openRoom(new GroupId(freshGroup));
            return true;
        });
        concurrently(10, i -> () -> {
            rooms.addMember(new GroupId(freshGroup), OWNER);
            return true;
        });
        // then
        assertThat(jdbc.queryForObject("select count(*) from chat_room where group_id = ?", Long.class, freshGroup))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select count(*) from chat_room_member where room_id = ?", Long.class, roomIdFor(freshGroup)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("메시지 저장이 실패하면 순서 번호 증가도 롤백한다")
    void failedInsertRollsBackSequence() {
        // given
        UUID key = UUID.randomUUID();
        var saved = send(OWNER, key, "saved").message();
        // when / then
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                    var room = repository.findLockedRoom(roomId).orElseThrow();
                    long seq = room.nextSeq();
                    repository.updateRoom(room);
                    repository.insertMessage(
                            ChatMessage.text(roomId, seq, OWNER, "duplicate", saved.clientMessageKey(), Instant.now()));
                }))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(lastSeq()).isEqualTo(1);
        assertThat(messageCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("저장된 메시지와 참여 종료 시각은 마이크로초 정밀도다")
    void persistedTimestampsHaveMicrosecondPrecision() {
        // given / when
        var saved = send(OWNER, UUID.randomUUID(), "timestamp").message();
        rooms.removeMember(new GroupId(groupId), OWNER);
        rooms.closeRoom(new GroupId(groupId));
        // then
        assertThat(saved.sentAt()).isEqualTo(saved.sentAt().truncatedTo(ChronoUnit.MICROS));
        Instant persisted = jdbc.queryForObject(
                "select sent_at from chat_message where id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(),
                saved.id());
        assertThat(persisted).isEqualTo(saved.sentAt());
        for (String column : List.of("created_at", "closed_at")) {
            Instant time = jdbc.queryForObject(
                    "select " + column + " from chat_room where id = ?",
                    (rs, row) -> rs.getTimestamp(1).toInstant(),
                    roomId);
            assertThat(time).isEqualTo(time.truncatedTo(ChronoUnit.MICROS));
        }
        for (String column : List.of("joined_at", "left_at")) {
            Instant time = jdbc.queryForObject(
                    "select " + column + " from chat_room_member where room_id = ?",
                    (rs, row) -> rs.getTimestamp(1).toInstant(),
                    roomId);
            assertThat(time).isEqualTo(time.truncatedTo(ChronoUnit.MICROS));
        }
    }

    @Test
    @DisplayName("채팅의 모든 API는 미로그인 요청을 거절한다")
    @WithAnonymousUser
    void allEndpointsRequireLogin() throws Exception {
        // given / when / then
        mvc.perform(get("/api/chat/rooms")).andExpect(status().isUnauthorized());
        mvc.perform(get(messagePath())).andExpect(status().isUnauthorized());
        postMessage(UUID.randomUUID(), "anonymous").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("채팅 API 문서에 응답 필드와 오류 코드가 있고 인증 회원 매개변수는 숨긴다")
    void openApiDocumentsChatContract() throws Exception {
        // given / when
        JsonNode spec = body(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()));
        // then
        JsonNode paths = spec.path("paths");
        JsonNode listing = paths.path("/api/chat/rooms").path("get");
        JsonNode sending = paths.path("/api/chat/rooms/{roomId}/messages").path("post");
        JsonNode reading = paths.path("/api/chat/rooms/{roomId}/messages").path("get");
        for (JsonNode operation : List.of(listing, sending, reading)) {
            assertThat(operation.path("summary").asText()).isNotBlank();
            assertThat(operation.path("tags").toString()).contains("채팅");
            assertThat(operation.path("responses").has("401")).isTrue();
            for (JsonNode parameter : operation.path("parameters")) {
                assertThat(parameter.path("name").asText()).isNotEqualTo("memberId");
            }
        }
        assertArraySuccessResponse(listing, "ChatRoomResponse");
        assertArraySuccessResponse(reading, "ChatMessageResponse");
        assertThat(sending.path("responses").has("201")).isTrue();
        assertThat(sending.path("responses").has("200")).isTrue();
        assertThat(sending.path("responses").path("409").path("description").asText())
                .contains("CHAT_ROOM_CLOSED");
        for (JsonNode operation : List.of(sending, reading)) {
            assertThat(operation
                            .path("responses")
                            .path("403")
                            .path("description")
                            .asText())
                    .contains("CHAT_NOT_ROOM_MEMBER");
            assertThat(operation
                            .path("responses")
                            .path("404")
                            .path("description")
                            .asText())
                    .contains("CHAT_ROOM_NOT_FOUND");
            assertThat(operation
                            .path("responses")
                            .path("400")
                            .path("description")
                            .asText())
                    .contains("COMMON_INVALID_INPUT");
        }
        assertThat(reading.path("responses").path("400").path("description").asText())
                .contains("CHAT_INVALID_MESSAGE_RANGE");
        JsonNode schemas = spec.path("components").path("schemas");
        assertDocumentedProperties(
                schemas.path("ChatMessageResponse"),
                "messageId",
                "seq",
                "senderId",
                "type",
                "content",
                "sentAt",
                "hidden");
        assertDocumentedProperties(schemas.path("ChatRoomResponse"), "roomId", "groupId", "status", "lastSeq");
        assertDocumentedProperties(schemas.path("SendMessageRequest"), "clientMessageKey", "content");
    }

    @Test
    @DisplayName("방의 그룹 중복과 상태 및 종료 시각 제약을 데이터베이스가 방어한다")
    void databaseEnforcesRoomConstraints() {
        // given / when / then
        assertThatThrownBy(() -> jdbc.update(
                        "insert into chat_room (id, group_id, status, created_at) values (?, ?, 'OPEN', now())",
                        UUID.randomUUID(),
                        groupId))
                .isInstanceOf(DataIntegrityViolationException.class);
        for (String values :
                List.of("'INVALID', 0, null", "'OPEN', -1, null", "'CLOSED', 0, null", "'OPEN', 0, now()")) {
            assertThatThrownBy(() -> jdbc.update(
                            "insert into chat_room (id, group_id, created_at, status, last_seq, closed_at) values (?,"
                                    + " ?, now(), "
                                    + values + ")",
                            UUID.randomUUID(),
                            UUID.randomUUID()))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    @DisplayName("활성 참여 구간 중복과 없는 방 참조를 데이터베이스가 막는다")
    void databaseEnforcesMembershipConstraints() {
        // given / when / then
        assertThatThrownBy(() -> jdbc.update(
                        "insert into chat_room_member (id, room_id, member_id, first_visible_seq, joined_at) values"
                                + " (?, ?, ?, 0, now())",
                        UUID.randomUUID(),
                        roomId,
                        OWNER.value()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "insert into chat_room_member (id, room_id, member_id, first_visible_seq, joined_at) values"
                                + " (?, ?, ?, 0, now())",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        OWNER.value()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("메시지 순서와 키 중복 및 잘못된 텍스트 저장을 데이터베이스가 막는다")
    void databaseEnforcesMessageConstraints() {
        // given
        UUID key = UUID.randomUUID();
        send(OWNER, key, "saved");
        // when / then
        assertInvalidRawMessage(roomId, 1, OWNER.value(), "TEXT", "duplicate seq", UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "TEXT", "duplicate key", key);
        assertInvalidRawMessage(UUID.randomUUID(), 2, OWNER.value(), "TEXT", "missing room", UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, null, "TEXT", "missing sender", UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "TEXT", "missing key", null);
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "TEXT", null, UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "TEXT", "", UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "TEXT", "a".repeat(1001), UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "INVALID", "invalid type", UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, null, "IMAGE", null, UUID.randomUUID());
        assertInvalidRawMessage(roomId, 2, OWNER.value(), "IMAGE", null, null);
        assertThat(messageCount()).isEqualTo(1);
    }

    private void assertInvalidRawMessage(
            UUID targetRoom, long seq, UUID sender, String type, String content, UUID key) {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into chat_message (id, room_id, seq, sender_id, type, content, client_message_key,"
                                + " sent_at) values (?, ?, ?, ?, ?, ?, ?, now())",
                        UUID.randomUUID(),
                        targetRoom,
                        seq,
                        sender,
                        type,
                        content,
                        key))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void assertArraySuccessResponse(JsonNode operation, String itemSchema) {
        JsonNode schema = operation
                .path("responses")
                .path("200")
                .path("content")
                .path("application/json")
                .path("schema");
        assertThat(schema.path("type").asText()).isEqualTo("array");
        assertThat(schema.path("items").path("$ref").asText()).isEqualTo("#/components/schemas/" + itemSchema);
    }

    private void assertDocumentedProperties(JsonNode schema, String... names) {
        assertThat(schema.path("properties").propertyNames()).containsExactlyInAnyOrder(names);
        for (String name : names) {
            JsonNode property = schema.path("properties").path(name);
            assertThat(property.path("description").asText()).as(name).isNotBlank();
            assertThat(property.has("example")).as(name).isTrue();
        }
    }

    private void assertForbidden(UUID targetRoom) throws Exception {
        mvc.perform(post("/api/chat/rooms/{roomId}/messages", targetRoom)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                new com.mogu.chat.api.SendMessageRequest(UUID.randomUUID(), "forbidden"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CHAT_NOT_ROOM_MEMBER"));
        mvc.perform(get("/api/chat/rooms/{roomId}/messages", targetRoom))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CHAT_NOT_ROOM_MEMBER"));
    }

    private void assertVisibleSequences(Long... expected) throws Exception {
        assertThat(sequences(body(mvc.perform(get(messagePath())).andExpect(status().isOk()))))
                .containsExactly(expected);
        assertThat(sequences(body(
                        mvc.perform(get(messagePath()).param("afterSeq", "0")).andExpect(status().isOk()))))
                .containsExactly(expected);
        assertThat(sequences(body(mvc.perform(get(messagePath()).param("beforeSeq", "1000"))
                        .andExpect(status().isOk()))))
                .containsExactly(expected);
    }

    private List<Long> sequences(JsonNode response) {
        List<Long> result = new ArrayList<>();
        response.forEach(item -> result.add(item.path("seq").asLong()));
        return result;
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private ResultActions postMessage(UUID key, String content) throws Exception {
        return mvc.perform(post(messagePath())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new com.mogu.chat.api.SendMessageRequest(key, content))));
    }

    private String messagePath() {
        return "/api/chat/rooms/" + roomId + "/messages";
    }

    private SendMessageResult send(MemberId member, UUID key, String content) {
        return messages.send(roomId, member, key, content);
    }

    private UUID roomIdFor(UUID group) {
        return jdbc.queryForObject("select id from chat_room where group_id = ?", UUID.class, group);
    }

    private long lastSeq() {
        return jdbc.queryForObject("select last_seq from chat_room where id = ?", Long.class, roomId);
    }

    private long messageCount() {
        return jdbc.queryForObject("select count(*) from chat_message where room_id = ?", Long.class, roomId);
    }

    private static void await(java.util.concurrent.Future<?> future) {
        try {
            future.get(20, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new AssertionError("Concurrent transaction failed", exception);
        }
    }

    private static <T> List<T> concurrently(int count, IntFunction<Callable<T>> action) throws Exception {
        var ready = new CountDownLatch(count);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(count)) {
            List<java.util.concurrent.Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Callable<T> task = action.apply(i);
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) throw new AssertionError("Start barrier timed out");
                    return task.call();
                }));
            }
            try {
                assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            List<T> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(30, TimeUnit.SECONDS));
            return results;
        }
    }
}
