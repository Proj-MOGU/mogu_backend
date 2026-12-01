package com.mogu.report.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mogu.auth.infrastructure.*;
import com.mogu.common.auth.*;
import com.mogu.common.error.BusinessException;
import com.mogu.report.application.*;
import com.mogu.report.domain.*;
import com.mogu.sanction.api.AdminDispositionController;
import com.mogu.sanction.application.*;
import com.mogu.sanction.domain.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AdminReportController.class, AdminDispositionController.class})
@ActiveProfiles("test")
@Import({
    PiiKeyConfig.class,
    SecurityConfig.class,
    RegistrationKeyConfig.class,
    PendingRegistrationAuthenticationConverter.class,
    JwtKeyConfig.class,
    MemberAuthenticationConverter.class,
    JsonAuthenticationEntryPoint.class
})
@WithLoginOperator
class AdminOperationsControllerTest {
    private static final UUID ID = UUID.fromString("00000000-0000-7000-8000-000000000002");
    private static final OperatorId OPERATOR = OperatorId.from("00000000-0000-7000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final String DISPOSE = """
            {"targetMemberId":"%s","type":"SUSPENSION","durationDays":7,"reportIds":["%s"],
             "reasonCode":"FRAUD","detail":"처분 사유","provider":"provider","idToken":"test-placeholder"}
            """.formatted(ID, ID);
    private static final String LIFT = """
            {"reason":"해제 사유","provider":"provider","idToken":"test-placeholder"}
            """;
    private static final String DISMISS = """
            {"reportIds":["%s"],"reason":"기각 사유"}
            """.formatted(ID);
    private final MockMvc mvc;

    @MockitoBean
    private SanctionService sanctions;

    @MockitoBean
    private DispositionQueryService dispositions;

    @MockitoBean
    private ReportDismissalService dismissals;

    @MockitoBean
    private ReportQueryService reports;

    @Autowired
    AdminOperationsControllerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    @DisplayName("처분 요청은 운영자와 모든 명령 값을 전달하고 생성 결과를 반환한다")
    void disposesWithOperatorCommand() throws Exception {
        // given
        when(sanctions.dispose(any()))
                .thenReturn(new DispositionResult(ID, DispositionType.SUSPENSION, NOW, NOW.plusSeconds(604800)));
        // when
        var result = mvc.perform(post("/api/admin/dispositions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(DISPOSE));
        // then
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.dispositionId").value(ID.toString()))
                .andExpect(jsonPath("$.type").value("SUSPENSION"))
                .andExpect(jsonPath("$.startsAt").value(NOW.toString()))
                .andExpect(jsonPath("$.endsAt").value(NOW.plusSeconds(604800).toString()));
        var captor = ArgumentCaptor.forClass(DisposeCommand.class);
        verify(sanctions).dispose(captor.capture());
        assertThat(captor.getValue())
                .isEqualTo(new DisposeCommand(
                        OPERATOR,
                        new MemberId(ID),
                        DispositionType.SUSPENSION,
                        7,
                        List.of(ID),
                        ReasonCode.FRAUD,
                        "처분 사유",
                        "provider",
                        "test-placeholder"));
    }

    @Test
    @DisplayName("해제 요청은 운영자와 명령 값을 전달하고 생성 결과를 반환한다")
    void liftsWithOperatorCommand() throws Exception {
        // given
        when(sanctions.lift(any())).thenReturn(new LiftResult(ID, ID, NOW));
        // when
        var result = mvc.perform(post("/api/admin/dispositions/{id}/lift", ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(LIFT));
        // then
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.liftId").value(ID.toString()))
                .andExpect(jsonPath("$.dispositionId").value(ID.toString()))
                .andExpect(jsonPath("$.liftedAt").value(NOW.toString()));
        verify(sanctions).lift(new LiftCommand(OPERATOR, ID, "해제 사유", "provider", "test-placeholder"));
    }

    @Test
    @DisplayName("기각 요청은 운영자와 명령 값을 전달하고 기각한 신고 목록을 반환한다")
    void dismissesWithOperatorCommand() throws Exception {
        // given
        when(dismissals.dismiss(any())).thenReturn(List.of(ID));
        // when
        var result = mvc.perform(post("/api/admin/reports/dismissals")
                .contentType(MediaType.APPLICATION_JSON)
                .content(DISMISS));
        // then
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.dismissedReportIds[0]").value(ID.toString()));
        verify(dismissals).dismiss(new DismissReportsCommand(OPERATOR, List.of(ID), "기각 사유"));
    }

    @Test
    @DisplayName("회원 처분 이력의 모든 필드와 해제 정보를 반환한다")
    void returnsDispositionHistory() throws Exception {
        // given
        var lift = new LiftHistory(ID, OPERATOR.value(), "해제 사유", NOW);
        when(dispositions.findHistory(ID))
                .thenReturn(List.of(new DispositionHistory(
                        ID,
                        DispositionType.SUSPENSION,
                        7,
                        NOW,
                        NOW.plusSeconds(604800),
                        ReasonCode.FRAUD,
                        "처분 사유",
                        OPERATOR.value(),
                        NOW,
                        List.of(ID),
                        lift)));
        // when
        var result = mvc.perform(get("/api/admin/members/{id}/dispositions", ID));
        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dispositionId").value(ID.toString()))
                .andExpect(jsonPath("$[0].type").value("SUSPENSION"))
                .andExpect(jsonPath("$[0].durationDays").value(7))
                .andExpect(jsonPath("$[0].startsAt").value(NOW.toString()))
                .andExpect(jsonPath("$[0].endsAt").value(NOW.plusSeconds(604800).toString()))
                .andExpect(jsonPath("$[0].reasonCode").value("FRAUD"))
                .andExpect(jsonPath("$[0].detail").value("처분 사유"))
                .andExpect(jsonPath("$[0].operatorId").value(OPERATOR.toString()))
                .andExpect(jsonPath("$[0].decidedAt").value(NOW.toString()))
                .andExpect(jsonPath("$[0].reportIds[0]").value(ID.toString()))
                .andExpect(jsonPath("$[0].lift.liftId").value(ID.toString()))
                .andExpect(jsonPath("$[0].lift.operatorId").value(OPERATOR.toString()))
                .andExpect(jsonPath("$[0].lift.reason").value("해제 사유"))
                .andExpect(jsonPath("$[0].lift.liftedAt").value(NOW.toString()));
        verify(dispositions).findHistory(ID);
    }

    @Test
    @DisplayName("처리 중 신고 목록은 기본 페이지와 건수 및 다음 페이지 여부를 반환한다")
    void returnsPendingReports() throws Exception {
        // given
        when(reports.findPending(0, 20))
                .thenReturn(new PendingReportPageResult(
                        List.of(new PendingReport(ID, ReportTargetType.POST, ID, ID, ID, ReasonCode.FRAUD, NOW, 3)),
                        0,
                        20,
                        true));
        // when
        var result = mvc.perform(get("/api/admin/reports"));
        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items[0].reportId").value(ID.toString()))
                .andExpect(jsonPath("$.items[0].targetType").value("POST"))
                .andExpect(jsonPath("$.items[0].targetId").value(ID.toString()))
                .andExpect(jsonPath("$.items[0].reportedMemberId").value(ID.toString()))
                .andExpect(jsonPath("$.items[0].reporterId").value(ID.toString()))
                .andExpect(jsonPath("$.items[0].reasonCode").value("FRAUD"))
                .andExpect(jsonPath("$.items[0].reportedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.items[0].pendingCountForReportedMember").value(3));
        verify(reports).findPending(0, 20);
    }

    @Test
    @DisplayName("신고 상세의 증거 원문과 판단 정보를 반환한다")
    void returnsReportDetail() throws Exception {
        // given
        when(reports.getDetail(ID))
                .thenReturn(new ReportDetail(
                        ID,
                        ID,
                        ReportTargetType.MEMBER,
                        ID,
                        ID,
                        ReasonCode.FRAUD,
                        "신고 상세",
                        "{\"evidence\":true}",
                        NOW,
                        ReportStatus.DISMISSED,
                        new ReportDecisionView(ReportDecisionResult.DISMISSED, null, OPERATOR.value(), "기각 사유", NOW)));
        // when
        var result = mvc.perform(get("/api/admin/reports/{id}", ID));
        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(ID.toString()))
                .andExpect(jsonPath("$.reporterId").value(ID.toString()))
                .andExpect(jsonPath("$.targetType").value("MEMBER"))
                .andExpect(jsonPath("$.targetId").value(ID.toString()))
                .andExpect(jsonPath("$.reportedMemberId").value(ID.toString()))
                .andExpect(jsonPath("$.reasonCode").value("FRAUD"))
                .andExpect(jsonPath("$.detail").value("신고 상세"))
                .andExpect(jsonPath("$.evidenceSnapshot").value("{\"evidence\":true}"))
                .andExpect(jsonPath("$.reportedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.status").value("DISMISSED"))
                .andExpect(jsonPath("$.decision.result").value("DISMISSED"))
                .andExpect(jsonPath("$.decision.dispositionId").isEmpty())
                .andExpect(jsonPath("$.decision.operatorId").value(OPERATOR.toString()))
                .andExpect(jsonPath("$.decision.reason").value("기각 사유"))
                .andExpect(jsonPath("$.decision.decidedAt").value(NOW.toString()));
        verify(reports).getDetail(ID);
    }

    static Stream<Arguments> invalidBodies() {
        List<Arguments> cases = new ArrayList<>();
        cases.add(Arguments.of("/api/admin/dispositions", "{}"));
        cases.add(Arguments.of("/api/admin/dispositions/" + ID + "/lift", "{}"));
        cases.add(Arguments.of("/api/admin/reports/dismissals", "{}"));
        cases.add(Arguments.of("/api/admin/dispositions", replaceField(DISPOSE, "type", "\"UNKNOWN\"")));
        cases.add(Arguments.of("/api/admin/dispositions", replaceField(DISPOSE, "reasonCode", "\"UNKNOWN\"")));
        for (String field : List.of("targetMemberId", "type", "reportIds", "reasonCode", "detail"))
            cases.add(Arguments.of("/api/admin/dispositions", replaceField(DISPOSE, field, "null")));
        for (String field : List.of("reason", "provider", "idToken"))
            cases.add(Arguments.of("/api/admin/dispositions/" + ID + "/lift", replaceField(LIFT, field, "null")));
        for (String field : List.of("reason", "reportIds"))
            cases.add(Arguments.of("/api/admin/reports/dismissals", replaceField(DISMISS, field, "null")));
        for (String body : List.of(DISPOSE, DISMISS)) {
            String path = body.equals(DISPOSE) ? "/api/admin/dispositions" : "/api/admin/reports/dismissals";
            for (String ids : List.of(
                    "[]",
                    "[null]",
                    "[" + String.join(",", Collections.nCopies(101, "\"" + ID + "\"")) + "]",
                    "[\"invalid\"]")) cases.add(Arguments.of(path, replaceField(body, "reportIds", ids)));
        }
        for (var entry : Map.of(
                        "/api/admin/dispositions",
                        DISPOSE,
                        "/api/admin/dispositions/" + ID + "/lift",
                        LIFT,
                        "/api/admin/reports/dismissals",
                        DISMISS)
                .entrySet()) {
            String field = entry.getKey().equals("/api/admin/dispositions") ? "detail" : "reason";
            for (String text : List.of(" ", "a".repeat(1001)))
                cases.add(Arguments.of(entry.getKey(), replaceField(entry.getValue(), field, "\"" + text + "\"")));
        }
        cases.add(Arguments.of("/api/admin/dispositions", replaceField(DISPOSE, "targetMemberId", "\"invalid\"")));
        return cases.stream();
    }

    private static String replaceField(String body, String field, String value) {
        return body.replaceAll(
                "\"" + field + "\"\\s*:\\s*(\\[[^]]*]|\"[^\"]*\"|[0-9]+|null)", "\"" + field + "\":" + value);
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    @DisplayName("요청 필수값과 목록 크기 사유 길이 및 UUID 오류는 서비스를 호출하지 않는다")
    void rejectsInvalidBodies(String path, String body) throws Exception {
        // given
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(sanctions, dispositions, dismissals, reports);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api/admin/reports?size=0",
                "/api/admin/reports?size=101",
                "/api/admin/reports?page=-1",
                "/api/admin/reports/invalid",
                "/api/admin/members/invalid/dispositions"
            })
    @DisplayName("조회 페이지 범위와 경로 UUID 오류는 서비스를 호출하지 않는다")
    void rejectsInvalidQueryAndPath(String path) throws Exception {
        // given
        var request = get(path);
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(sanctions, dispositions, dismissals, reports);
    }

    @Test
    @DisplayName("해제 경로 UUID 오류는 서비스를 호출하지 않는다")
    void rejectsInvalidLiftPath() throws Exception {
        // given
        var request = post("/api/admin/dispositions/invalid/lift")
                .contentType(MediaType.APPLICATION_JSON)
                .content(LIFT);
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(sanctions);
    }

    @Test
    @DisplayName("처분 해제 기각 및 조회의 비즈니스 예외 상태와 코드를 전달한다")
    void propagatesBusinessErrors() throws Exception {
        // given
        when(sanctions.dispose(any())).thenThrow(new BusinessException(ReportErrorCode.REPORT_ALREADY_DECIDED));
        when(sanctions.lift(any())).thenThrow(new BusinessException(SanctionErrorCode.SANCTION_NOT_LIFTABLE));
        when(dismissals.dismiss(any()))
                .thenThrow(new BusinessException(ReportErrorCode.REPORT_OPERATOR_CONFLICT_OF_INTEREST));
        when(reports.getDetail(ID)).thenThrow(new BusinessException(ReportErrorCode.REPORT_NOT_FOUND));
        // when / then
        mvc.perform(post("/api/admin/dispositions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DISPOSE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REPORT_ALREADY_DECIDED"));
        mvc.perform(post("/api/admin/dispositions/{id}/lift", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LIFT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SANCTION_NOT_LIFTABLE"));
        mvc.perform(post("/api/admin/reports/dismissals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DISMISS))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REPORT_OPERATOR_CONFLICT_OF_INTEREST"));
        mvc.perform(get("/api/admin/reports/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPORT_NOT_FOUND"));
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    @WithAnonymousUser
    @DisplayName("인증이 없으면 모든 운영 API를 거절한다")
    void rejectsAnonymous(String method, String path, String body) throws Exception {
        // given
        var request = method.equals("GET")
                ? get(path)
                : post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isUnauthorized());
        verifyNoInteractions(sanctions, dispositions, dismissals, reports);
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    @WithLoginMember
    @DisplayName("회원 인증만 있으면 모든 운영 API를 거절한다")
    void rejectsNonOperator(String method, String path, String body) throws Exception {
        // given
        var request = method.equals("GET")
                ? get(path)
                : post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        // when
        var result = mvc.perform(request);
        // then
        result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("AUTH_OPERATOR_REQUIRED"));
        verifyNoInteractions(sanctions, dispositions, dismissals, reports);
    }

    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of("POST", "/api/admin/dispositions", DISPOSE),
                Arguments.of("POST", "/api/admin/dispositions/" + ID + "/lift", LIFT),
                Arguments.of("GET", "/api/admin/members/" + ID + "/dispositions", ""),
                Arguments.of("POST", "/api/admin/reports/dismissals", DISMISS),
                Arguments.of("GET", "/api/admin/reports", ""),
                Arguments.of("GET", "/api/admin/reports/" + ID, ""));
    }
}
