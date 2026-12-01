package com.mogu.groupbuy.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;

interface JpaParticipationRepository extends Repository<ParticipationJpaEntity, UUID> {
    ParticipationJpaEntity save(ParticipationJpaEntity entity);
}
