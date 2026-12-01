package com.mogu.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatMessageReportDismissedTest {
    @Test
    @DisplayName("정상 값으로 생성하면 각 필드 값을 반환한다")
    void returnsProvidedValues() {
        // given
        var reportId = UUID.fromString("00000000-0000-7000-8000-000000000001");
        var messageId = UUID.fromString("00000000-0000-7000-8000-000000000002");
        var reporterId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000003"));
        // when
        var event = new ChatMessageReportDismissed(reportId, messageId, reporterId);
        // then
        assertThat(event.reportId()).isEqualTo(reportId);
        assertThat(event.messageId()).isEqualTo(messageId);
        assertThat(event.reporterId()).isEqualTo(reporterId);
    }

    @Test
    @DisplayName("각 필드의 null을 거부한다")
    void rejectsNullFields() {
        // given
        var reportId = UUID.fromString("00000000-0000-7000-8000-000000000001");
        var messageId = UUID.fromString("00000000-0000-7000-8000-000000000002");
        var reporterId = new MemberId(UUID.fromString("00000000-0000-7000-8000-000000000003"));
        // when
        // then
        assertThatThrownBy(() -> new ChatMessageReportDismissed(null, messageId, reporterId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ChatMessageReportDismissed(reportId, null, reporterId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ChatMessageReportDismissed(reportId, messageId, null))
                .isInstanceOf(NullPointerException.class);
    }
}
