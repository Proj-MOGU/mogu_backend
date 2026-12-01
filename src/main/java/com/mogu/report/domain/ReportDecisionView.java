package com.mogu.report.domain;

import java.time.Instant;
import java.util.*;

public record ReportDecisionView(
        ReportDecisionResult result, UUID dispositionId, UUID operatorId, String reason, Instant decidedAt) {}
