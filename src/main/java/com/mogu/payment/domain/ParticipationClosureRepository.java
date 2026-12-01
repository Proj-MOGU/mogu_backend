package com.mogu.payment.domain;

public interface ParticipationClosureRepository {
    boolean record(ParticipationClosure closure);

    boolean exists(ParticipationId participationId);
}
