package com.mogu.groupbuy.infrastructure;

import java.util.UUID;
import org.springframework.data.repository.Repository;

interface JpaGroupBuyRepository extends Repository<GroupBuyJpaEntity, UUID> {
    GroupBuyJpaEntity saveAndFlush(GroupBuyJpaEntity entity);

    boolean existsByPostId(UUID postId);
}
