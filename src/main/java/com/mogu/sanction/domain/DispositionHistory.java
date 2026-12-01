package com.mogu.sanction.domain;

import com.mogu.report.domain.ReasonCode;
import java.time.Instant;
import java.util.*;

public record DispositionHistory(
        UUID dispositionId,
        DispositionType type,
        Integer durationDays,
        Instant startsAt,
        Instant endsAt,
        ReasonCode reasonCode,
        String detail,
        UUID operatorId,
        Instant decidedAt,
        List<UUID> reportIds,
        LiftHistory lift) {
    public DispositionHistory {
        reportIds = List.copyOf(reportIds);
    }
}
