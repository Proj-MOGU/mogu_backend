package com.mogu.sanction.application;

import com.mogu.sanction.domain.DispositionType;
import java.time.Instant;
import java.util.UUID;

public record DispositionResult(UUID dispositionId, DispositionType type, Instant startsAt, Instant endsAt) {}
