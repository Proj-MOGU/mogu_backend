package com.mogu.sanction.application;

import java.time.Instant;
import java.util.UUID;

public record LiftResult(UUID liftId, UUID dispositionId, Instant liftedAt) {}
