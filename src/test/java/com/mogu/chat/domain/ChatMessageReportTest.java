package com.mogu.chat.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ChatMessageReportTest {
    private static final Instant NANOS = Instant.parse("2026-12-01T00:00:00.123456789Z");
    private static final Instant MICROS = Instant.parse("2026-12-01T00:00:00.123456Z");
    private final UUID messageId = UUID.randomUUID();
    private final MemberId reporter = new MemberId(UUID.randomUUID());

    @Test
    @DisplayName("신고 생성 시 식별자와 모든 필드를 보존하고 시각을 마이크로초로 자른다")
    void creationPreservesFieldsAndTruncatesTimestamps() {
        // given
        UUID reportId = UUID.randomUUID();
        // when
        var report = ChatMessageReport.create(reportId, messageId, reporter, ChatMessageReportStatus.REPORTED, NANOS);
        // then
        assertThat(report.id()).isNotNull();
        assertThat(report.reportId()).isEqualTo(reportId);
        assertThat(report.messageId()).isEqualTo(messageId);
        assertThat(report.reporterId()).isEqualTo(reporter);
        assertThat(report.status()).isEqualTo(ChatMessageReportStatus.REPORTED);
        assertThat(report.createdAt()).isEqualTo(MICROS);
        assertThat(report.updatedAt()).isEqualTo(MICROS);
    }

    @ParameterizedTest
    @EnumSource(
            value = ChatMessageReportStatus.class,
            names = {"DISMISSED", "UPHELD"})
    @DisplayName("접수 상태만 기각이나 위반 확인으로 전이하고 수정 시각을 자른다")
    void reportedTransitionsToTerminalState(ChatMessageReportStatus status) {
        // given
        var report = report(reporter, ChatMessageReportStatus.REPORTED);
        // when
        var result = report.transitionTo(status, NANOS.plusSeconds(1));
        // then
        assertThat(result.id()).isEqualTo(report.id());
        assertThat(result.reportId()).isEqualTo(report.reportId());
        assertThat(result.messageId()).isEqualTo(messageId);
        assertThat(result.reporterId()).isEqualTo(reporter);
        assertThat(result.status()).isEqualTo(status);
        assertThat(result.createdAt()).isEqualTo(MICROS);
        assertThat(result.updatedAt()).isEqualTo(MICROS.plusSeconds(1));
        assertThat(report.status()).isEqualTo(ChatMessageReportStatus.REPORTED);
    }

    @ParameterizedTest
    @EnumSource(
            value = ChatMessageReportStatus.class,
            names = {"DISMISSED", "UPHELD"})
    @DisplayName("최종 상태는 어떤 후속 이벤트에도 바뀌지 않는다")
    void terminalStatesIgnoreAllTransitions(ChatMessageReportStatus status) {
        // given
        var report = report(reporter, status);
        // when / then
        for (var next : ChatMessageReportStatus.values()) {
            assertThat(report.transitionTo(next, NANOS.plusSeconds(1))).isSameAs(report);
        }
    }

    @Test
    @DisplayName("중복 접수는 상태와 시각을 바꾸지 않는다")
    void repeatedReportedStateDoesNotChangeTimestamp() {
        // given
        var report = report(reporter, ChatMessageReportStatus.REPORTED);
        // when / then
        assertThat(report.transitionTo(ChatMessageReportStatus.REPORTED, NANOS.plusSeconds(1)))
                .isSameAs(report);
    }

    @Test
    @DisplayName("위반 확인은 한 명이어도 기각 건수와 관계없이 전체 숨김한다")
    void upheldTakesPrecedenceOverReporterThreshold() {
        // given
        var upheld = report(reporter, ChatMessageReportStatus.UPHELD);
        // when / then
        assertThat(ChatMessageReport.isHiddenForAll(List.of(upheld))).isTrue();
        assertThat(ChatMessageReport.isHiddenForAll(
                        List.of(upheld, report(reporter, ChatMessageReportStatus.DISMISSED))))
                .isTrue();
    }

    @Test
    @DisplayName("접수 중인 서로 다른 신고자만 세며 두 명부터 전체 숨김한다")
    void countsDistinctReportedMembersAndExcludesDismissed() {
        // given
        var first = report(reporter, ChatMessageReportStatus.REPORTED);
        var other = new MemberId(UUID.randomUUID());
        // when / then
        assertThat(ChatMessageReport.isHiddenForAll(List.of())).isFalse();
        assertThat(ChatMessageReport.isHiddenForAll(List.of(first))).isFalse();
        assertThat(ChatMessageReport.isHiddenForAll(List.of(first, report(reporter, ChatMessageReportStatus.REPORTED))))
                .isFalse();
        assertThat(ChatMessageReport.isHiddenForAll(List.of(first, report(other, ChatMessageReportStatus.DISMISSED))))
                .isFalse();
        assertThat(ChatMessageReport.isHiddenForAll(List.of(first, report(other, ChatMessageReportStatus.REPORTED))))
                .isTrue();
        assertThat(ChatMessageReport.isHiddenForAll(List.of(
                        report(reporter, ChatMessageReportStatus.DISMISSED),
                        report(other, ChatMessageReportStatus.DISMISSED))))
                .isFalse();
    }

    private ChatMessageReport report(MemberId member, ChatMessageReportStatus status) {
        return ChatMessageReport.create(UUID.randomUUID(), messageId, member, status, NANOS);
    }
}
