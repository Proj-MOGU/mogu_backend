package com.mogu.chat.application;

import com.mogu.chat.domain.ChatMessageReport;
import com.mogu.chat.domain.ChatMessageReportStatus;
import com.mogu.chat.domain.ChatRepository;
import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatMessageReportService {
    private static final Logger log = LoggerFactory.getLogger(ChatMessageReportService.class);
    private final ChatRepository repository;

    public ChatMessageReportService(ChatRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void apply(UUID reportId, UUID messageId, MemberId reporterId, ChatMessageReportStatus status) {
        if (repository.findLockedMessage(messageId).isEmpty()) return;
        var existing = repository.findReport(reportId);
        if (existing.isPresent()) {
            var report = existing.get();
            if (!report.messageId().equals(messageId) || !report.reporterId().equals(reporterId)) {
                log.warn("Ignoring inconsistent chat report event: reportId={}", reportId);
                return;
            }
            var updated = report.transitionTo(status, Instant.now());
            if (updated != report) repository.updateReport(updated);
        } else {
            repository.insertReport(ChatMessageReport.create(reportId, messageId, reporterId, status, Instant.now()));
        }
        repository.updateMessageHiddenForAll(
                messageId, ChatMessageReport.isHiddenForAll(repository.findReports(messageId)));
    }
}
