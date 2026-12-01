package com.mogu.report.infrastructure;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.*;
import com.mogu.report.domain.*;
import com.mogu.report.domain.ReasonCode;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;

class ReportMapperTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID OPERATOR = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID REPORT = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID REPORTER = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final UUID DISPOSITION = UUID.fromString("00000000-0000-0000-0000-000000000007");
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");

    @Test
    @DisplayName("Report 저장 매핑은 모든 필드를 보존한다")
    void mapsReportToJpaEntity() {
        // given
        var mapper = new ReportMapper();
        var model = Report.reconstitute(
                ID,
                new MemberId(REPORTER),
                ReportTargetType.CHAT_MESSAGE,
                TARGET,
                new MemberId(MEMBER),
                ReasonCode.OTHER,
                "상세 사유",
                "{\"text\":\"증거\"}",
                NOW);
        // when
        var actual = mapper.toJpaEntity(model);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.reporterId).isEqualTo(REPORTER);
        assertThat(actual.targetType).isEqualTo("CHAT_MESSAGE");
        assertThat(actual.targetId).isEqualTo(TARGET);
        assertThat(actual.reportedMemberId).isEqualTo(MEMBER);
        assertThat(actual.reasonCode).isEqualTo("OTHER");
        assertThat(actual.detail).isEqualTo("상세 사유");
        assertThat(actual.evidenceSnapshot).isEqualTo("{\"text\":\"증거\"}");
        assertThat(actual.reportedAt).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Report 복원 매핑은 모든 필드를 보존한다")
    void mapsReportToDomain() {
        // given
        var mapper = new ReportMapper();
        var entity = new ReportJpaEntity();
        entity.id = ID;
        entity.reporterId = REPORTER;
        entity.targetType = "CHAT_MESSAGE";
        entity.targetId = TARGET;
        entity.reportedMemberId = MEMBER;
        entity.reasonCode = "OTHER";
        entity.detail = "상세 사유";
        entity.evidenceSnapshot = "{\"text\":\"증거\"}";
        entity.reportedAt = NOW;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.reporterId()).isEqualTo(new MemberId(REPORTER));
        assertThat(actual.targetType()).isEqualTo(ReportTargetType.CHAT_MESSAGE);
        assertThat(actual.targetId()).isEqualTo(TARGET);
        assertThat(actual.reportedMemberId()).isEqualTo(new MemberId(MEMBER));
        assertThat(actual.reasonCode()).isEqualTo(ReasonCode.OTHER);
        assertThat(actual.detail()).isEqualTo("상세 사유");
        assertThat(actual.evidenceSnapshot()).isEqualTo("{\"text\":\"증거\"}");
        assertThat(actual.reportedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Report의 선택 필드는 양방향으로 null을 보존한다")
    void preservesReportNullableFields() {
        // given
        var mapper = new ReportMapper();
        var model = Report.reconstitute(
                ID,
                new MemberId(REPORTER),
                ReportTargetType.CHAT_MESSAGE,
                TARGET,
                new MemberId(MEMBER),
                ReasonCode.OTHER,
                null,
                "{\"text\":\"증거\"}",
                NOW);
        // when
        var entity = mapper.toJpaEntity(model);
        var restored = mapper.toDomain(entity);
        // then
        assertThat(entity.detail).isNull();
        assertThat(restored.detail()).isNull();
    }

    @Test
    @DisplayName("ReportDecision 저장 매핑은 모든 필드를 보존한다")
    void mapsReportDecisionToJpaEntity() {
        // given
        var mapper = new ReportDecisionMapper();
        var model = ReportDecision.reconstitute(
                ID, REPORT, ReportDecisionResult.UPHELD, DISPOSITION, new OperatorId(OPERATOR), "상세 사유", NOW);
        // when
        var actual = mapper.toJpaEntity(model);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.reportId).isEqualTo(REPORT);
        assertThat(actual.result).isEqualTo("UPHELD");
        assertThat(actual.dispositionId).isEqualTo(DISPOSITION);
        assertThat(actual.operatorId).isEqualTo(OPERATOR);
        assertThat(actual.reason).isEqualTo("상세 사유");
        assertThat(actual.decidedAt).isEqualTo(NOW);
    }

    @Test
    @DisplayName("ReportDecision 복원 매핑은 모든 필드를 보존한다")
    void mapsReportDecisionToDomain() {
        // given
        var mapper = new ReportDecisionMapper();
        var entity = new ReportDecisionJpaEntity();
        entity.id = ID;
        entity.reportId = REPORT;
        entity.result = "UPHELD";
        entity.dispositionId = DISPOSITION;
        entity.operatorId = OPERATOR;
        entity.reason = "상세 사유";
        entity.decidedAt = NOW;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.reportId()).isEqualTo(REPORT);
        assertThat(actual.result()).isEqualTo(ReportDecisionResult.UPHELD);
        assertThat(actual.dispositionId()).isEqualTo(DISPOSITION);
        assertThat(actual.operatorId()).isEqualTo(new OperatorId(OPERATOR));
        assertThat(actual.reason()).isEqualTo("상세 사유");
        assertThat(actual.decidedAt()).isEqualTo(NOW);
    }
}
