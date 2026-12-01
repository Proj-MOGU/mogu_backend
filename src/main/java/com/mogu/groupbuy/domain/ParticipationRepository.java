package com.mogu.groupbuy.domain;

public interface ParticipationRepository {
    /** Atomically saves the current state and inserts pending events, then clears the pending events. */
    void save(Participation participation);
}
