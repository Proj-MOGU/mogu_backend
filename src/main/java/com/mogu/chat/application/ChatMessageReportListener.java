package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessageReportStatus;
import com.mogu.common.event.ChatMessageReportDismissed;
import com.mogu.common.event.ChatMessageReportUpheld;
import com.mogu.common.event.ChatMessageReported;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ChatMessageReportListener {
    private final ChatMessageReportService service;

    public ChatMessageReportListener(ChatMessageReportService service) {
        this.service = service;
    }

    @EventListener
    public void on(ChatMessageReported event) {
        service.apply(event.reportId(), event.messageId(), event.reporterId(), ChatMessageReportStatus.REPORTED);
    }

    @EventListener
    public void on(ChatMessageReportDismissed event) {
        service.apply(event.reportId(), event.messageId(), event.reporterId(), ChatMessageReportStatus.DISMISSED);
    }

    @EventListener
    public void on(ChatMessageReportUpheld event) {
        service.apply(event.reportId(), event.messageId(), event.reporterId(), ChatMessageReportStatus.UPHELD);
    }
}
