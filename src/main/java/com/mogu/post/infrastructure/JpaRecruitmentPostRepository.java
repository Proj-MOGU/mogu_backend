package com.mogu.post.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface JpaRecruitmentPostRepository extends JpaRepository<RecruitmentPostJpaEntity, UUID> {}
