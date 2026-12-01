package com.mogu.chat.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.chat.domain.ChatMessageReport;
import com.mogu.chat.domain.ChatMessageReportStatus;
import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ChatMessageReportMapperTest {
    private final ChatMapper mapper = new ChatMapper();
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID REPORT = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID MESSAGE = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-4000-8000-000000000004");
    private static final Instant CREATED = Instant.parse("2026-12-01T00:00:00.123456Z");
    private static final Instant UPDATED = CREATED.plusSeconds(1);

    @ParameterizedTest
    @EnumSource(ChatMessageReportStatus.class)
    @DisplayName("신고 엔티티의 모든 필드를 도메인으로 복원한다")
    void mapsReportToDomain(ChatMessageReportStatus status) {
        // given
        var entity = new ChatMessageReportJpaEntity();
        entity.id = ID;
        entity.reportId = REPORT;
        entity.messageId = MESSAGE;
        entity.reporterId = MEMBER;
        entity.status = status;
        entity.createdAt = CREATED;
        entity.updatedAt = UPDATED;
        // when
        var result = mapper.toDomain(entity);
        // then
        assertThat(result.id()).isEqualTo(ID);
        assertThat(result.reportId()).isEqualTo(REPORT);
        assertThat(result.messageId()).isEqualTo(MESSAGE);
        assertThat(result.reporterId()).isEqualTo(new MemberId(MEMBER));
        assertThat(result.status()).isEqualTo(status);
        assertThat(result.createdAt()).isEqualTo(CREATED);
        assertThat(result.updatedAt()).isEqualTo(UPDATED);
    }

    @ParameterizedTest
    @EnumSource(ChatMessageReportStatus.class)
    @DisplayName("신고 도메인의 모든 필드를 엔티티로 변환한다")
    void mapsReportToJpaEntity(ChatMessageReportStatus status) {
        // given
        var report = new ChatMessageReport(ID, REPORT, MESSAGE, new MemberId(MEMBER), status, CREATED, UPDATED);
        // when
        var result = mapper.toJpaEntity(report);
        // then
        assertThat(result.id).isEqualTo(ID);
        assertThat(result.reportId).isEqualTo(REPORT);
        assertThat(result.messageId).isEqualTo(MESSAGE);
        assertThat(result.reporterId).isEqualTo(MEMBER);
        assertThat(result.status).isEqualTo(status);
        assertThat(result.createdAt).isEqualTo(CREATED);
        assertThat(result.updatedAt).isEqualTo(UPDATED);
    }
}
