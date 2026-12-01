package com.mogu.sanction.application;

import com.mogu.common.auth.OperatorId;
import java.util.UUID;

public record LiftCommand(OperatorId operatorId, UUID dispositionId, String reason, String provider, String idToken) {}
