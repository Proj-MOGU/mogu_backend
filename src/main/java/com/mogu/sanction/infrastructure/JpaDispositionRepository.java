package com.mogu.sanction.infrastructure;

import java.util.*;
import org.springframework.data.repository.Repository;

interface JpaDispositionRepository extends Repository<DispositionJpaEntity, UUID> {
    Optional<DispositionJpaEntity> findById(UUID id);

    @org.springframework.data.jpa.repository.Query(
            "select d from DispositionJpaEntity d where d.memberId = :memberId and d.type <> 'WARNING' and not exists (select l.id from LiftJpaEntity l where l.dispositionId = d.id)")
    List<DispositionJpaEntity> findUnliftedByMemberId(
            @org.springframework.data.repository.query.Param("memberId") UUID memberId);
}
