package com.mogu.report.domain;

import java.time.Instant;
import java.util.*;

public record ReportDetail(
        UUID reportId,
        UUID reporterId,
        ReportTargetType targetType,
        UUID targetId,
        UUID reportedMemberId,
        ReasonCode reasonCode,
        String detail,
        String evidenceSnapshot,
        Instant reportedAt,
        ReportStatus status,
        ReportDecisionView decision) {}
