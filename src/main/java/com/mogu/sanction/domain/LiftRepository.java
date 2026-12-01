package com.mogu.sanction.domain;

import java.util.*;

public interface LiftRepository {
    void save(Lift lift);

    boolean existsByDispositionId(UUID dispositionId);
}
