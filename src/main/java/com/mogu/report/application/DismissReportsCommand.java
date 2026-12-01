package com.mogu.report.application;

import com.mogu.common.auth.OperatorId;
import java.util.*;

public record DismissReportsCommand(OperatorId operatorId, List<UUID> reportIds, String reason) {
    public DismissReportsCommand {
        if (reportIds != null) reportIds = Collections.unmodifiableList(new ArrayList<>(reportIds));
    }
}
