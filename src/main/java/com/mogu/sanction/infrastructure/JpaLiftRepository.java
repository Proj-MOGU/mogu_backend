package com.mogu.sanction.infrastructure;

import java.util.*;
import org.springframework.data.repository.Repository;

interface JpaLiftRepository extends Repository<LiftJpaEntity, UUID> {
    Optional<LiftJpaEntity> findById(UUID id);

    boolean existsByDispositionId(UUID dispositionId);
}
