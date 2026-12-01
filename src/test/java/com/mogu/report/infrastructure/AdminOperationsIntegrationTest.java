package com.mogu.report.infrastructure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.*;
import com.mogu.report.application.*;
import com.mogu.report.domain.*;
import com.mogu.sanction.application.*;
import com.mogu.sanction.domain.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(AdminOperationsIntegrationTest.EventConfiguration.class)
class AdminOperationsIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");
    private static final OperatorId OPERATOR = OperatorId.from("00000000-0000-7000-8000-000000000001");

    @MockitoBean
    private OperatorReauthentication reauthentication;

    @MockitoBean
    private OperatorIdentity identity;

    @MockitoBean
    private SanctionTimeProvider time;

    private final ReportDismissalService dismissals;
    private final ReportQueryService queries;
    private final DispositionQueryService history;
    private final SanctionService sanctions;
    private final ReportRepository reports;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final EventProbe events;
    private final MockMvc mvc;
    private MemberId member;

    @Autowired
    AdminOperationsIntegrationTest(
            ReportDismissalService dismissals,
            ReportQueryService queries,
            DispositionQueryService history,
            SanctionService sanctions,
            ReportRepository reports,
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            EventProbe events,
            MockMvc mvc) {
        this.dismissals = dismissals;
        this.queries = queries;
        this.history = history;
        this.sanctions = sanctions;
        this.reports = reports;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(manager);
        this.events = events;
        this.mvc = mvc;
    }

    @BeforeEach
    void setUp() {
        jdbc.execute(
                "TRUNCATE TABLE sanction_disposition_report, sanction_lift, report_decision, sanction_disposition, sanction_member_state, report");
        member = new MemberId(UUID.randomUUID());
        events.clear();
        when(time.now()).thenReturn(NOW);
        when(identity.isSameMember(any(), any())).thenReturn(false);
    }

    @AfterEach
    void clearProbe() {
        events.clear();
    }

    @Test
    @DisplayName("신고 두 개 기각은 처분 없는 기각 판단 두 개를 기록한다")
    void dismissesTwoReports() {
        // given
        var first = report(member, ReportTargetType.MEMBER, NOW);
        var second = report(member, ReportTargetType.POST, NOW);
        // when
        var result = dismissals.dismiss(dismiss(first.id(), second.id()));
        // then
        assertThat(result).containsExactly(first.id(), second.id());
        assertThat(jdbc.queryForList("SELECT * FROM report_decision"))
                .hasSize(2)
                .allSatisfy(row -> {
                    assertThat(row.get("result")).isEqualTo("DISMISSED");
                    assertThat(row.get("disposition_id")).isNull();
                    assertThat(row.get("operator_id")).isEqualTo(OPERATOR.value());
                    assertThat(row.get("reason")).isEqualTo("기각 사유");
                    assertThat(row.get("decided_at")).isNotNull();
                });
        verifyNoInteractions(reauthentication);
    }

    @Test
    @DisplayName("채팅과 회원 신고를 함께 기각하면 채팅 종료 이벤트만 정확히 한 번 발행한다")
    void publishesOnlyChatDismissal() {
        // given
        var chat = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        var profile = report(member, ReportTargetType.MEMBER, NOW);
        // when
        dismissals.dismiss(dismiss(chat.id(), profile.id()));
        // then
        assertThat(events.dismissed)
                .containsExactly(new ChatMessageReportDismissed(chat.id(), chat.targetId(), chat.reporterId()));
        assertThat(events.outsideTransaction).isFalse();
        assertThat(count("report_decision")).isEqualTo(2);
    }

    @Test
    @DisplayName("없는 신고가 섞이면 판단과 이벤트를 남기지 않는다")
    void rejectsMissingReportAtomically() {
        // given
        var report = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        // when
        var failure = catchThrowableOfType(
                () -> dismissals.dismiss(dismiss(report.id(), UUID.randomUUID())), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_NOT_FOUND);
        assertThat(count("report_decision")).isZero();
        assertThat(events.dismissed).isEmpty();
    }

    @Test
    @DisplayName("이미 판단한 신고가 섞이면 새로운 판단을 남기지 않는다")
    void rejectsDecidedReportAtomically() {
        // given
        var decided = report(member, ReportTargetType.MEMBER, NOW);
        var pending = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        sanctions.dispose(dispose(decided));
        events.clear();
        // when
        var failure = catchThrowableOfType(
                () -> dismissals.dismiss(dismiss(pending.id(), decided.id())), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_ALREADY_DECIDED);
        assertThat(count("report_decision")).isEqualTo(1);
        assertThat(queries.getDetail(pending.id()).status()).isEqualTo(ReportStatus.PENDING);
        assertThat(events.dismissed).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("신고자 또는 피신고자와 같은 운영자의 기각은 일괄 거절한다")
    void rejectsOperatorConflict(boolean reporterConflict) {
        // given
        var first = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        var second = report(new MemberId(UUID.randomUUID()), ReportTargetType.MEMBER, NOW);
        when(identity.isSameMember(OPERATOR, reporterConflict ? second.reporterId() : second.reportedMemberId()))
                .thenReturn(true);
        // when
        var failure = catchThrowableOfType(
                () -> dismissals.dismiss(dismiss(first.id(), second.id())), BusinessException.class);
        // then
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_OPERATOR_CONFLICT_OF_INTEREST);
        assertThat(count("report_decision")).isZero();
        assertThat(events.dismissed).isEmpty();
    }

    @Test
    @DisplayName("동기 기각 이벤트 구독자가 실패하면 판단 전체가 롤백된다")
    void rollsBackWhenDismissalListenerFails() {
        // given
        var first = report(member, ReportTargetType.MEMBER, NOW);
        var chat = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        events.reject.set(true);
        // when
        var failure = catchThrowable(() -> dismissals.dismiss(dismiss(first.id(), chat.id())));
        // then
        assertThat(failure).isInstanceOf(ListenerFailure.class);
        assertThat(count("report_decision")).isZero();
        assertThat(events.dismissed).isEmpty();
    }

    @Test
    @DisplayName("동일 신고의 기각과 처분이 경합하면 한 판단만 커밋된다")
    void serializesDismissalAgainstDisposition() throws Exception {
        // given
        var report = report(member, ReportTargetType.MEMBER, NOW);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        // 두 트랜잭션이 미판단 확인을 마친 뒤 INSERT 유일 제약에서 경합하게 한다.
        when(identity.isSameMember(OPERATOR, report.reporterId())).thenAnswer(invocation -> {
            ready.countDown();
            if (!start.await(20, TimeUnit.SECONDS)) throw new TimeoutException();
            return false;
        });
        List<Object> results = new ArrayList<>();
        // when
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Object> dismissal = executor.submit(() -> outcome(() -> dismissals.dismiss(dismiss(report.id()))));
            Future<Object> disposition = executor.submit(() -> outcome(() -> sanctions.dispose(dispose(report))));
            try {
                assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            results.add(dismissal.get(30, TimeUnit.SECONDS));
            results.add(disposition.get(30, TimeUnit.SECONDS));
        }
        // then
        assertThat(results.stream().filter(BusinessException.class::isInstance).map(BusinessException.class::cast))
                .singleElement()
                .satisfies(
                        failure -> assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_ALREADY_DECIDED));
        assertThat(count("report_decision")).isEqualTo(1);
        if (results.get(1) instanceof BusinessException) {
            assertThat(count("sanction_disposition")).isZero();
            assertThat(count("sanction_disposition_report")).isZero();
            assertThat(count("sanction_member_state")).isZero();
            assertThat(events.sanctioned).isEmpty();
        } else {
            assertThat(results.get(1)).isInstanceOf(DispositionResult.class);
            assertThat(count("sanction_disposition")).isEqualTo(1);
            assertThat(events.sanctioned).hasSize(1);
        }
    }

    @Test
    @DisplayName("처리 중 신고만 피신고자별 건수 접수 시각 신고 ID 순으로 정렬한다")
    void sortsPendingByCountTimeAndId() {
        // given
        var fixture = pendingFixture();
        // when
        var result = queries.findPending(0, 20);
        // then
        assertThat(result.items()).extracting(PendingReport::reportId).containsExactlyElementsOf(fixture);
        assertThat(result.items())
                .extracting(PendingReport::pendingCountForReportedMember)
                .containsExactly(3L, 3L, 3L, 2L, 2L, 1L);
        assertThat(result.hasNext()).isFalse();
    }

    @Test
    @DisplayName("두 개씩 페이지를 조회하면 다음 페이지 여부와 다음 내용을 반환한다")
    void paginatesPendingReports() {
        // given
        var fixture = pendingFixture();
        // when
        var first = queries.findPending(0, 2);
        var second = queries.findPending(1, 2);
        var last = queries.findPending(2, 2);
        var empty = queries.findPending(3, 2);
        // then
        assertThat(first.items()).extracting(PendingReport::reportId).containsExactlyElementsOf(fixture.subList(0, 2));
        assertThat(first.page()).isZero();
        assertThat(first.size()).isEqualTo(2);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.items()).extracting(PendingReport::reportId).containsExactlyElementsOf(fixture.subList(2, 4));
        assertThat(second.hasNext()).isTrue();
        assertThat(last.items()).extracting(PendingReport::reportId).containsExactlyElementsOf(fixture.subList(4, 6));
        assertThat(last.hasNext()).isFalse();
        assertThat(empty.items()).isEmpty();
        assertThat(empty.hasNext()).isFalse();
    }

    @Test
    @DisplayName("신고 상세는 처리 중 기각 위반 확인의 상태와 판단 원문을 반환한다")
    void returnsPendingDismissedAndUpheldDetails() {
        // given
        var pending = report(member, ReportTargetType.MEMBER, NOW);
        var dismissed = report(member, ReportTargetType.POST, NOW);
        var upheld = report(member, ReportTargetType.CHAT_MESSAGE, NOW);
        dismissals.dismiss(dismiss(dismissed.id()));
        var disposition = sanctions.dispose(dispose(upheld));
        // when
        var pendingDetail = queries.getDetail(pending.id());
        var dismissedDetail = queries.getDetail(dismissed.id());
        var upheldDetail = queries.getDetail(upheld.id());
        // then
        assertThat(pendingDetail)
                .isEqualTo(new ReportDetail(
                        pending.id(),
                        pending.reporterId().value(),
                        pending.targetType(),
                        pending.targetId(),
                        member.value(),
                        pending.reasonCode(),
                        pending.detail(),
                        pending.evidenceSnapshot(),
                        NOW,
                        ReportStatus.PENDING,
                        null));
        assertThat(dismissedDetail.status()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(dismissedDetail.decision().result()).isEqualTo(ReportDecisionResult.DISMISSED);
        assertThat(dismissedDetail.decision().dispositionId()).isNull();
        assertThat(dismissedDetail.decision().operatorId()).isEqualTo(OPERATOR.value());
        assertThat(dismissedDetail.decision().reason()).isEqualTo("기각 사유");
        assertThat(dismissedDetail.decision().decidedAt()).isNotNull();
        assertThat(upheldDetail.status()).isEqualTo(ReportStatus.UPHELD);
        assertThat(upheldDetail.decision())
                .isEqualTo(new ReportDecisionView(
                        ReportDecisionResult.UPHELD, disposition.dispositionId(), OPERATOR.value(), "처분 사유", NOW));
        var failure = catchThrowableOfType(() -> queries.getDetail(UUID.randomUUID()), BusinessException.class);
        assertThat(failure.errorCode()).isEqualTo(ReportErrorCode.REPORT_NOT_FOUND);
    }

    @Test
    @DisplayName("처분 이력은 최신순으로 근거 신고와 해제 정보를 반환하고 없는 회원은 빈 목록이다")
    void returnsHistoryWithReportsAndLift() {
        // given
        var firstReport = report(member, ReportTargetType.MEMBER, NOW);
        var secondReport = report(member, ReportTargetType.POST, NOW);
        var first = sanctions.dispose(dispose(firstReport));
        when(time.now()).thenReturn(NOW.plusSeconds(1));
        var second = sanctions.dispose(dispose(secondReport));
        var lift =
                sanctions.lift(new LiftCommand(OPERATOR, second.dispositionId(), "해제 사유", "provider", "placeholder"));
        // when
        var result = history.findHistory(member.value());
        // then
        assertThat(result)
                .extracting(DispositionHistory::dispositionId)
                .containsExactly(second.dispositionId(), first.dispositionId());
        assertThat(result.getFirst())
                .isEqualTo(new DispositionHistory(
                        second.dispositionId(),
                        DispositionType.SUSPENSION,
                        7,
                        NOW.plusSeconds(1),
                        NOW.plusSeconds(604801),
                        ReasonCode.FRAUD,
                        "처분 사유",
                        OPERATOR.value(),
                        NOW.plusSeconds(1),
                        List.of(secondReport.id()),
                        new LiftHistory(lift.liftId(), OPERATOR.value(), "해제 사유", NOW.plusSeconds(1))));
        assertThat(result.getLast().reportIds()).containsExactly(firstReport.id());
        assertThat(result.getLast().lift()).isNull();
        assertThat(history.findHistory(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("동일 시각 처분 이력은 처분 ID 오름차순이고 여러 근거 신고를 포함한다")
    void ordersHistoryTiesAndIncludesAllReports() {
        // given
        var firstReport = report(member, ReportTargetType.MEMBER, NOW);
        var secondReport = report(member, ReportTargetType.POST, NOW);
        var first = sanctions.dispose(new DisposeCommand(
                OPERATOR,
                member,
                DispositionType.WARNING,
                null,
                List.of(firstReport.id(), secondReport.id()),
                ReasonCode.FRAUD,
                "처분 사유",
                null,
                null));
        var second = sanctions.dispose(dispose(report(member, ReportTargetType.MEMBER, NOW)));
        // when
        var result = history.findHistory(member.value());
        // then
        assertThat(result)
                .extracting(DispositionHistory::dispositionId)
                .containsExactlyElementsOf(sortedIds(first.dispositionId(), second.dispositionId()));
        assertThat(result.stream()
                        .filter(item -> item.dispositionId().equals(first.dispositionId()))
                        .findFirst()
                        .orElseThrow()
                        .reportIds())
                .containsExactlyInAnyOrder(firstReport.id(), secondReport.id());
    }

    @Test
    @WithLoginOperator
    @DisplayName("처분 API 이력 조회 해제 API 이후 이력에 해제 정보가 표시된다")
    void dispositionHistoryLiftApiFlow() throws Exception {
        // given
        var report = report(member, ReportTargetType.MEMBER, NOW);
        var body = """
                {"targetMemberId":"%s","type":"SUSPENSION","durationDays":7,"reportIds":["%s"],
                 "reasonCode":"FRAUD","detail":"처분 사유"}
                """.formatted(member.value(), report.id());
        // when
        var created = mvc.perform(post("/api/admin/dispositions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonMapper.builder()
                .build()
                .readTree(created)
                .path("dispositionId")
                .asText();
        // then
        mvc.perform(get("/api/admin/members/{id}/dispositions", member.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dispositionId").value(id))
                .andExpect(jsonPath("$[0].lift").isEmpty());
        mvc.perform(post("/api/admin/dispositions/{id}/lift", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"reason":"해제 사유","provider":"provider","idToken":"placeholder"}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dispositionId").value(id));
        mvc.perform(get("/api/admin/members/{id}/dispositions", member.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lift.liftId").isNotEmpty())
                .andExpect(jsonPath("$[0].lift.operatorId").value(OPERATOR.toString()))
                .andExpect(jsonPath("$[0].lift.reason").value("해제 사유"))
                .andExpect(jsonPath("$[0].lift.liftedAt").value(NOW.toString()));
        verify(reauthentication).confirm(OPERATOR, "provider", "placeholder");
    }

    private List<UUID> pendingFixture() {
        MemberId a = member;
        MemberId b = new MemberId(UUID.randomUUID());
        MemberId c = new MemberId(UUID.randomUUID());
        // B는 가장 오래되어도 신고 건수가 적으므로 마지막이다.
        var b1 = report(b, ReportTargetType.MEMBER, NOW.minusSeconds(100));
        var a3 = report(a, ReportTargetType.POST, NOW.plusSeconds(1));
        var a1 = report(a, ReportTargetType.MEMBER, NOW);
        var a2 = report(a, ReportTargetType.CHAT_MESSAGE, NOW);
        var c2 = report(c, ReportTargetType.POST, NOW.plusSeconds(1));
        var c1 = report(c, ReportTargetType.MEMBER, NOW);
        var decided = report(c, ReportTargetType.MEMBER, NOW.minusSeconds(100));
        dismissals.dismiss(dismiss(decided.id()));
        var orderedA = new ArrayList<>(sortedIds(a1.id(), a2.id()));
        orderedA.addAll(List.of(a3.id(), c1.id(), c2.id(), b1.id()));
        return orderedA;
    }

    private Report report(MemberId target, ReportTargetType type, Instant reportedAt) {
        var report = Report.create(
                new MemberId(UUID.randomUUID()),
                type,
                type == ReportTargetType.MEMBER ? target.value() : UUID.randomUUID(),
                target,
                ReasonCode.FRAUD,
                "신고 내용",
                " {\"content\": \"증거 원문\"} ",
                reportedAt);
        transactions.executeWithoutResult(tx -> reports.save(report));
        return report;
    }

    private DismissReportsCommand dismiss(UUID... ids) {
        return new DismissReportsCommand(OPERATOR, List.of(ids), "기각 사유");
    }

    private DisposeCommand dispose(Report report) {
        return new DisposeCommand(
                OPERATOR,
                report.reportedMemberId(),
                DispositionType.SUSPENSION,
                7,
                List.of(report.id()),
                ReasonCode.FRAUD,
                "처분 사유",
                null,
                null);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    private Object outcome(Callable<?> action) throws Exception {
        try {
            return action.call();
        } catch (BusinessException failure) {
            return failure;
        }
    }

    // PostgreSQL uuid 정렬은 부호 없는 바이트 순서다.
    private static List<UUID> sortedIds(UUID... ids) {
        return Arrays.stream(ids).sorted(Comparator.comparing(UUID::toString)).toList();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class EventConfiguration {
        @Bean
        EventProbe adminOperationsEventProbe() {
            return new EventProbe();
        }
    }

    static class ListenerFailure extends RuntimeException {}

    static class EventProbe {
        final List<ChatMessageReportDismissed> dismissed = new CopyOnWriteArrayList<>();
        final List<MemberSanctioned> sanctioned = new CopyOnWriteArrayList<>();
        final AtomicBoolean reject = new AtomicBoolean();
        final AtomicBoolean outsideTransaction = new AtomicBoolean();

        @EventListener
        public void dismissed(ChatMessageReportDismissed event) {
            if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())
                outsideTransaction.set(true);
            if (reject.get()) throw new ListenerFailure();
            dismissed.add(event);
        }

        @EventListener
        public void sanctioned(MemberSanctioned event) {
            sanctioned.add(event);
        }

        void clear() {
            dismissed.clear();
            sanctioned.clear();
            reject.set(false);
            outsideTransaction.set(false);
        }
    }
}
