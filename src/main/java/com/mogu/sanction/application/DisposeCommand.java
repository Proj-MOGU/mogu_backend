package com.mogu.sanction.application;

import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.OperatorId;
import com.mogu.report.domain.ReasonCode;
import com.mogu.sanction.domain.DispositionType;
import java.util.List;
import java.util.UUID;

public record DisposeCommand(
        OperatorId operatorId,
        MemberId targetMemberId,
        DispositionType type,
        Integer durationDays,
        List<UUID> reportIds,
        ReasonCode reasonCode,
        String detail,
        String provider,
        String idToken) {
    public DisposeCommand {
        if (reportIds != null) reportIds = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(reportIds));
    }
}
