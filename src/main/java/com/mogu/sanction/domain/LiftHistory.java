package com.mogu.sanction.domain;

import java.time.Instant;
import java.util.*;

public record LiftHistory(UUID liftId, UUID operatorId, String reason, Instant liftedAt) {}
