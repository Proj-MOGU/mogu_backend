package com.mogu.sanction.infrastructure;

import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.*;
import com.mogu.report.domain.ReasonCode;
import com.mogu.sanction.domain.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;

class SanctionMapperTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID OPERATOR = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID REPORT = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID REPORTER = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final UUID DISPOSITION = UUID.fromString("00000000-0000-0000-0000-000000000007");
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00.123456Z");

    @Test
    @DisplayName("Disposition 저장 매핑은 모든 필드를 보존한다")
    void mapsDispositionToJpaEntity() {
        // given
        var mapper = new DispositionMapper();
        var model = Disposition.reconstitute(
                ID,
                new MemberId(MEMBER),
                DispositionType.SUSPENSION,
                7,
                NOW,
                NOW.plusSeconds(604800),
                ReasonCode.OTHER,
                "상세 사유",
                new OperatorId(OPERATOR),
                NOW,
                List.of(REPORT));
        // when
        var actual = mapper.toJpaEntity(model);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.memberId).isEqualTo(MEMBER);
        assertThat(actual.type).isEqualTo("SUSPENSION");
        assertThat(actual.durationDays).isEqualTo(7);
        assertThat(actual.startsAt).isEqualTo(NOW);
        assertThat(actual.endsAt).isEqualTo(NOW.plusSeconds(604800));
        assertThat(actual.reasonCode).isEqualTo("OTHER");
        assertThat(actual.detail).isEqualTo("상세 사유");
        assertThat(actual.operatorId).isEqualTo(OPERATOR);
        assertThat(actual.decidedAt).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Disposition 복원 매핑은 모든 필드를 보존한다")
    void mapsDispositionToDomain() {
        // given
        var mapper = new DispositionMapper();
        var entity = new DispositionJpaEntity();
        entity.id = ID;
        entity.memberId = MEMBER;
        entity.type = "SUSPENSION";
        entity.durationDays = 7;
        entity.startsAt = NOW;
        entity.endsAt = NOW.plusSeconds(604800);
        entity.reasonCode = "OTHER";
        entity.detail = "상세 사유";
        entity.operatorId = OPERATOR;
        entity.decidedAt = NOW;
        // when
        var actual = mapper.toDomain(entity, List.of(REPORT));
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.memberId()).isEqualTo(new MemberId(MEMBER));
        assertThat(actual.type()).isEqualTo(DispositionType.SUSPENSION);
        assertThat(actual.durationDays()).isEqualTo(7);
        assertThat(actual.startsAt()).isEqualTo(NOW);
        assertThat(actual.endsAt()).isEqualTo(NOW.plusSeconds(604800));
        assertThat(actual.reasonCode()).isEqualTo(ReasonCode.OTHER);
        assertThat(actual.detail()).isEqualTo("상세 사유");
        assertThat(actual.operatorId()).isEqualTo(new OperatorId(OPERATOR));
        assertThat(actual.decidedAt()).isEqualTo(NOW);
        assertThat(actual.reportIds()).isEqualTo(List.of(REPORT));
    }

    @Test
    @DisplayName("Disposition의 선택 필드는 양방향으로 null을 보존한다")
    void preservesDispositionNullableFields() {
        // given
        var mapper = new DispositionMapper();
        var model = Disposition.reconstitute(
                ID,
                new MemberId(MEMBER),
                DispositionType.SUSPENSION,
                7,
                NOW,
                null,
                ReasonCode.OTHER,
                "상세 사유",
                new OperatorId(OPERATOR),
                NOW,
                List.of(REPORT));
        // when
        var entity = mapper.toJpaEntity(model);
        var restored = mapper.toDomain(entity, List.of(REPORT));
        // then
        assertThat(entity.endsAt).isNull();
        assertThat(restored.endsAt()).isNull();
    }

    @Test
    @DisplayName("Lift 저장 매핑은 모든 필드를 보존한다")
    void mapsLiftToJpaEntity() {
        // given
        var mapper = new LiftMapper();
        var model = Lift.reconstitute(ID, DISPOSITION, new OperatorId(OPERATOR), "상세 사유", NOW);
        // when
        var actual = mapper.toJpaEntity(model);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.dispositionId).isEqualTo(DISPOSITION);
        assertThat(actual.operatorId).isEqualTo(OPERATOR);
        assertThat(actual.reason).isEqualTo("상세 사유");
        assertThat(actual.liftedAt).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Lift 복원 매핑은 모든 필드를 보존한다")
    void mapsLiftToDomain() {
        // given
        var mapper = new LiftMapper();
        var entity = new LiftJpaEntity();
        entity.id = ID;
        entity.dispositionId = DISPOSITION;
        entity.operatorId = OPERATOR;
        entity.reason = "상세 사유";
        entity.liftedAt = NOW;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.dispositionId()).isEqualTo(DISPOSITION);
        assertThat(actual.operatorId()).isEqualTo(new OperatorId(OPERATOR));
        assertThat(actual.reason()).isEqualTo("상세 사유");
        assertThat(actual.liftedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("MemberSanctionState 저장 매핑은 모든 필드를 보존한다")
    void mapsMemberSanctionStateToJpaEntity() {
        // given
        var mapper = new MemberSanctionStateMapper();
        var model = MemberSanctionState.reconstitute(new MemberId(MEMBER), NOW, false, NOW);
        // when
        var actual = mapper.toJpaEntity(model);
        // then
        assertThat(actual.memberId).isEqualTo(MEMBER);
        assertThat(actual.loginBlockedUntil).isEqualTo(NOW);
        assertThat(actual.permanentlyBanned).isEqualTo(false);
        assertThat(actual.updatedAt).isEqualTo(NOW);
    }

    @Test
    @DisplayName("MemberSanctionState 복원 매핑은 모든 필드를 보존한다")
    void mapsMemberSanctionStateToDomain() {
        // given
        var mapper = new MemberSanctionStateMapper();
        var entity = new MemberSanctionStateJpaEntity();
        entity.memberId = MEMBER;
        entity.loginBlockedUntil = NOW;
        entity.permanentlyBanned = false;
        entity.updatedAt = NOW;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.memberId()).isEqualTo(new MemberId(MEMBER));
        assertThat(actual.loginBlockedUntil()).isEqualTo(NOW);
        assertThat(actual.permanentlyBanned()).isEqualTo(false);
        assertThat(actual.updatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("MemberSanctionState의 선택 필드는 양방향으로 null을 보존한다")
    void preservesMemberSanctionStateNullableFields() {
        // given
        var mapper = new MemberSanctionStateMapper();
        var model = MemberSanctionState.reconstitute(new MemberId(MEMBER), null, false, NOW);
        // when
        var entity = mapper.toJpaEntity(model);
        var restored = mapper.toDomain(entity);
        // then
        assertThat(entity.loginBlockedUntil).isNull();
        assertThat(restored.loginBlockedUntil()).isNull();
    }
}
