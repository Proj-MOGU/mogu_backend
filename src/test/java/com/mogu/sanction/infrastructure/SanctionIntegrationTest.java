package com.mogu.sanction.infrastructure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.*;
import com.mogu.report.domain.*;
import com.mogu.sanction.application.*;
import com.mogu.sanction.domain.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@Import(SanctionIntegrationTest.EventConfiguration.class)
class SanctionIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");
    private static final OperatorId OPERATOR = new OperatorId(UUID.randomUUID());

    @MockitoBean
    private OperatorReauthentication reauthentication;

    @MockitoBean
    private OperatorIdentity identity;

    @MockitoBean
    private SanctionTimeProvider time;

    private final SanctionService service;
    private final ReportRepository reports;
    private final ReportDecisionRepository decisions;
    private final LiftRepository lifts;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final EventProbe events;
    private MemberId member;

    @Autowired
    SanctionIntegrationTest(
            SanctionService service,
            ReportRepository reports,
            ReportDecisionRepository decisions,
            LiftRepository lifts,
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            EventProbe events) {
        this.service = service;
        this.reports = reports;
        this.decisions = decisions;
        this.lifts = lifts;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(manager);
        this.events = events;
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
    void resetProbe() {
        events.clear();
    }

    @Test
    @DisplayName("칠 일 정지는 이벤트 한 개와 최종 상태 및 판단을 저장한다")
    void suspendsForSevenDays() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        // when
        var result = service.dispose(command(member, DispositionType.SUSPENSION, 7, report));
        // then
        Instant end = NOW.plus(Duration.ofDays(7));
        assertThat(result.endsAt()).isEqualTo(end);
        assertThat(events.sanctioned()).containsExactly(new MemberSanctioned(member, end));
        assertState(end, false);
        assertThat(count("sanction_disposition")).isEqualTo(1);
        assertThat(count("sanction_disposition_report")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT result FROM report_decision WHERE report_id = ?", String.class, report.id()))
                .isEqualTo("UPHELD");
        verify(reauthentication, never()).confirm(any(), any(), any());
    }

    @Test
    @DisplayName("삼십 일 정지 중 하루 정지는 기록만 추가하고 이벤트를 보내지 않는다")
    void shorterSuspensionDoesNotReduceBlock() {
        // given
        service.dispose(command(member, DispositionType.SUSPENSION, 30, report(member, ReportTargetType.MEMBER)));
        events.clear();
        // when
        service.dispose(command(member, DispositionType.SUSPENSION, 1, report(member, ReportTargetType.POST)));
        // then
        assertThat(events.all).isEmpty();
        assertThat(count("sanction_disposition")).isEqualTo(2);
        assertState(NOW.plus(Duration.ofDays(30)), false);
    }

    @Test
    @DisplayName("기간 정지에 영구 정지를 추가한 뒤 해제하면 기간 정지로 복원한다")
    void restoresTemporaryBlockAfterPermanentLift() {
        // given
        var temporary = service.dispose(
                command(member, DispositionType.SUSPENSION, 30, report(member, ReportTargetType.MEMBER)));
        events.clear();
        // when
        var permanent = service.dispose(
                command(member, DispositionType.PERMANENT_BAN, null, report(member, ReportTargetType.POST)));
        // then
        assertThat(events.sanctioned()).containsExactly(new MemberSanctioned(member, null));
        assertState(null, true);
        events.clear();
        service.lift(liftCommand(permanent.dispositionId()));
        assertThat(events.sanctioned()).containsExactly(new MemberSanctioned(member, temporary.endsAt()));
        assertState(temporary.endsAt(), false);
        assertThat(events.lifted()).isEmpty();
        verify(reauthentication, times(2)).confirm(OPERATOR, "provider", "token");
    }

    @Test
    @DisplayName("유일한 제재를 해제하면 차단 해제 이벤트를 한 번 발행한다")
    void liftsOnlySanction() {
        // given
        var disposition = service.dispose(
                command(member, DispositionType.SUSPENSION, 7, report(member, ReportTargetType.MEMBER)));
        events.clear();
        // when
        var result = service.lift(liftCommand(disposition.dispositionId()));
        // then
        assertThat(result.dispositionId()).isEqualTo(disposition.dispositionId());
        assertThat(events.lifted()).containsExactly(new MemberSanctionLifted(member));
        assertThat(events.sanctioned()).isEmpty();
        assertState(null, false);
        assertThat(count("sanction_lift")).isEqualTo(1);
    }

    @Test
    @DisplayName("경고는 인용 판단과 차단 없는 상태를 저장하고 이벤트를 보내지 않는다")
    void warningHasNoBlockOrEvent() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        // when
        service.dispose(command(member, DispositionType.WARNING, null, report));
        // then
        assertThat(events.all).isEmpty();
        assertState(null, false);
        assertThat(jdbc.queryForObject(
                        "SELECT result FROM report_decision WHERE report_id = ?", String.class, report.id()))
                .isEqualTo("UPHELD");
    }

    @Test
    @DisplayName("채팅 메시지 신고를 인용하면 신고 정보로 이벤트를 한 번 보낸다")
    void publishesChatReportUpheld() {
        // given
        var report = report(member, ReportTargetType.CHAT_MESSAGE);
        // when
        service.dispose(command(member, DispositionType.WARNING, null, report));
        // then
        assertThat(events.chat())
                .containsExactly(new ChatMessageReportUpheld(report.id(), report.targetId(), report.reporterId()));
    }

    @Test
    @DisplayName("이미 판단된 신고로 다시 처분하면 충돌하며 기록을 추가하지 않는다")
    void rejectsAlreadyDecidedReport() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        service.dispose(command(member, DispositionType.WARNING, null, report));
        events.clear();
        // when
        var failure = catchThrowableOfType(
                () -> service.dispose(command(member, DispositionType.SUSPENSION, 7, report)), BusinessException.class);
        // then
        assertError(failure, ReportErrorCode.REPORT_ALREADY_DECIDED);
        assertThat(count("sanction_disposition")).isEqualTo(1);
        assertThat(count("report_decision")).isEqualTo(1);
        assertThat(events.all).isEmpty();
    }

    @Test
    @DisplayName("다른 회원의 신고를 근거로 처분하면 거절하고 모든 쓰기를 롤백한다")
    void rejectsMismatchedTarget() {
        // given
        var report = report(new MemberId(UUID.randomUUID()), ReportTargetType.POST);
        // when
        var failure = catchThrowableOfType(
                () -> service.dispose(command(member, DispositionType.SUSPENSION, 7, report)), BusinessException.class);
        // then
        assertError(failure, SanctionErrorCode.SANCTION_REPORT_TARGET_MISMATCH);
        assertNoWrites();
    }

    @Test
    @DisplayName("이미 해제한 처분과 경고 및 만료된 정지는 해제할 수 없다")
    void rejectsRepeatedWarningAndExpiredLifts() {
        // given
        var active = service.dispose(
                command(member, DispositionType.SUSPENSION, 1, report(member, ReportTargetType.MEMBER)));
        service.lift(liftCommand(active.dispositionId()));
        var warning = service.dispose(
                command(member, DispositionType.WARNING, null, report(member, ReportTargetType.MEMBER)));
        var expiring = service.dispose(
                command(member, DispositionType.SUSPENSION, 1, report(member, ReportTargetType.MEMBER)));
        when(time.now()).thenReturn(NOW.plus(Duration.ofDays(1)));
        events.clear();
        // when
        var repeated =
                catchThrowableOfType(() -> service.lift(liftCommand(active.dispositionId())), BusinessException.class);
        var warningFailure =
                catchThrowableOfType(() -> service.lift(liftCommand(warning.dispositionId())), BusinessException.class);
        var expired = catchThrowableOfType(
                () -> service.lift(liftCommand(expiring.dispositionId())), BusinessException.class);
        // then
        assertError(repeated, SanctionErrorCode.SANCTION_ALREADY_LIFTED);
        assertError(warningFailure, SanctionErrorCode.SANCTION_NOT_LIFTABLE);
        assertError(expired, SanctionErrorCode.SANCTION_NOT_LIFTABLE);
        assertThat(count("sanction_lift")).isEqualTo(1);
        assertThat(events.all).isEmpty();
    }

    @Test
    @DisplayName("영구 정지 재인증 실패는 원래 예외를 전달하고 아무것도 쓰지 않는다")
    void reauthenticationFailureLeavesNoWrites() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        var expected = new BusinessException(SanctionErrorCode.SANCTION_OPERATOR_CONFLICT_OF_INTEREST);
        doThrow(expected).when(reauthentication).confirm(OPERATOR, "provider", "token");
        // when
        var actual =
                catchThrowable(() -> service.dispose(command(member, DispositionType.PERMANENT_BAN, null, report)));
        // then
        assertThat(actual).isSameAs(expected);
        assertNoWrites();
    }

    @Test
    @DisplayName("동기 이벤트 구독자의 예외는 처분 판단 상태를 모두 롤백한다")
    void listenerFailureRollsBackAllWrites() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        events.reject.set(true);
        // when
        var failure = catchThrowable(() -> service.dispose(command(member, DispositionType.SUSPENSION, 7, report)));
        // then
        assertThat(failure).isInstanceOf(ListenerFailure.class);
        assertNoWrites();
    }

    @Test
    @DisplayName("대상 회원이나 신고자와 같은 운영자는 처분할 수 없다")
    void rejectsOperatorConflict() {
        // given
        var report = report(member, ReportTargetType.MEMBER);
        when(identity.isSameMember(OPERATOR, member)).thenReturn(true);
        // when
        var targetFailure = catchThrowableOfType(
                () -> service.dispose(command(member, DispositionType.SUSPENSION, 7, report)), BusinessException.class);
        when(identity.isSameMember(OPERATOR, member)).thenReturn(false);
        when(identity.isSameMember(OPERATOR, report.reporterId())).thenReturn(true);
        var reporterFailure = catchThrowableOfType(
                () -> service.dispose(command(member, DispositionType.SUSPENSION, 7, report)), BusinessException.class);
        // then
        assertError(targetFailure, SanctionErrorCode.SANCTION_OPERATOR_CONFLICT_OF_INTEREST);
        assertError(reporterFailure, SanctionErrorCode.SANCTION_OPERATOR_CONFLICT_OF_INTEREST);
        assertNoWrites();
    }

    @Test
    @DisplayName("같은 회원의 삼십 일과 하루 동시 처분은 최종 상태와 마지막 이벤트를 삼십 일로 유지한다")
    void serializesConcurrentDispositionsForMember() throws Exception {
        // given
        var longCommand = command(member, DispositionType.SUSPENSION, 30, report(member, ReportTargetType.MEMBER));
        var shortCommand = command(member, DispositionType.SUSPENSION, 1, report(member, ReportTargetType.POST));
        // when
        var results = concurrently(longCommand, shortCommand);
        // then
        assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(DispositionResult.class));
        assertThat(count("sanction_disposition")).isEqualTo(2);
        assertState(NOW.plus(Duration.ofDays(30)), false);
        assertThat(events.sanctioned()).isNotEmpty();
        assertThat(events.sanctioned().getLast())
                .isEqualTo(new MemberSanctioned(member, NOW.plus(Duration.ofDays(30))));
    }

    @Test
    @DisplayName("같은 신고의 동시 처분은 하나만 성공하고 다른 하나는 충돌한다")
    void serializesConcurrentDecisionsForReport() throws Exception {
        // given
        var command = command(member, DispositionType.SUSPENSION, 7, report(member, ReportTargetType.MEMBER));
        // when
        var results = concurrently(command, command);
        // then
        assertThat(results.stream().filter(DispositionResult.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(BusinessException.class::isInstance).map(BusinessException.class::cast))
                .singleElement()
                .satisfies(failure -> assertError(failure, ReportErrorCode.REPORT_ALREADY_DECIDED));
        assertThat(count("report_decision")).isEqualTo(1);
        assertThat(count("sanction_disposition")).isEqualTo(1);
        assertThat(events.sanctioned()).hasSize(1);
    }

    private List<Object> concurrently(DisposeCommand first, DisposeCommand second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> futures = new ArrayList<>();
            for (var command : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(20, TimeUnit.SECONDS)) throw new TimeoutException();
                    try {
                        return service.dispose(command);
                    } catch (BusinessException failure) {
                        return failure;
                    }
                }));
            }
            try {
                assertThat(ready.await(20, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            List<Object> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(30, TimeUnit.SECONDS));
            return results;
        }
    }

    private Report report(MemberId target, ReportTargetType type) {
        var report = Report.create(
                new MemberId(UUID.randomUUID()),
                type,
                type == ReportTargetType.MEMBER ? target.value() : UUID.randomUUID(),
                target,
                ReasonCode.FRAUD,
                null,
                "{\"content\":\"신고 증거\"}",
                NOW);
        transactions.executeWithoutResult(tx -> reports.save(report));
        return report;
    }

    private DisposeCommand command(MemberId target, DispositionType type, Integer days, Report report) {
        return new DisposeCommand(
                OPERATOR, target, type, days, List.of(report.id()), ReasonCode.FRAUD, "처분 상세 사유", "provider", "token");
    }

    private LiftCommand liftCommand(UUID id) {
        return new LiftCommand(OPERATOR, id, "해제 사유", "provider", "token");
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    private void assertState(Instant until, boolean permanent) {
        var state = jdbc.queryForMap("SELECT * FROM sanction_member_state WHERE member_id = ?", member.value());
        assertThat(state.get("permanently_banned")).isEqualTo(permanent);
        var stored = (java.sql.Timestamp) state.get("login_blocked_until");
        assertThat(stored == null ? null : stored.toInstant()).isEqualTo(until);
    }

    private void assertNoWrites() {
        assertThat(count("sanction_disposition")).isZero();
        assertThat(count("sanction_disposition_report")).isZero();
        assertThat(count("report_decision")).isZero();
        assertThat(count("sanction_member_state")).isZero();
        assertThat(count("sanction_lift")).isZero();
    }

    private void assertError(BusinessException failure, com.mogu.common.error.ErrorCode expected) {
        assertThat(failure.errorCode()).isEqualTo(expected);
        assertThat(failure.errorCode().status()).isEqualTo(expected.status());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class EventConfiguration {
        @Bean
        EventProbe sanctionEventProbe() {
            return new EventProbe();
        }
    }

    static class ListenerFailure extends RuntimeException {}

    static class EventProbe {
        final List<Object> all = new CopyOnWriteArrayList<>();
        final AtomicBoolean reject = new AtomicBoolean();

        @EventListener
        public void sanctioned(MemberSanctioned event) {
            record(event);
        }

        @EventListener
        public void lifted(MemberSanctionLifted event) {
            record(event);
        }

        @EventListener
        public void upheld(ChatMessageReportUpheld event) {
            record(event);
        }

        private void record(Object event) {
            if (reject.get()) throw new ListenerFailure();
            all.add(event);
        }

        List<MemberSanctioned> sanctioned() {
            return all.stream()
                    .filter(MemberSanctioned.class::isInstance)
                    .map(MemberSanctioned.class::cast)
                    .toList();
        }

        List<MemberSanctionLifted> lifted() {
            return all.stream()
                    .filter(MemberSanctionLifted.class::isInstance)
                    .map(MemberSanctionLifted.class::cast)
                    .toList();
        }

        List<ChatMessageReportUpheld> chat() {
            return all.stream()
                    .filter(ChatMessageReportUpheld.class::isInstance)
                    .map(ChatMessageReportUpheld.class::cast)
                    .toList();
        }

        void clear() {
            all.clear();
            reject.set(false);
        }
    }
}
