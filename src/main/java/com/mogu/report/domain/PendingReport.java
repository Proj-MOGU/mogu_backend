package com.mogu.report.domain;

import java.time.Instant;
import java.util.*;

public record PendingReport(
        UUID reportId,
        ReportTargetType targetType,
        UUID targetId,
        UUID reportedMemberId,
        UUID reporterId,
        ReasonCode reasonCode,
        Instant reportedAt,
        long pendingCountForReportedMember) {}
