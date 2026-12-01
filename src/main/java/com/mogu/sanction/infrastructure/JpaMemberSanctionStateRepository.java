package com.mogu.sanction.infrastructure;

import java.util.*;
import org.springframework.data.repository.Repository;

interface JpaMemberSanctionStateRepository extends Repository<MemberSanctionStateJpaEntity, UUID> {
    Optional<MemberSanctionStateJpaEntity> findById(UUID id);
}
