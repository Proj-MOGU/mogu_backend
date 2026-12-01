package com.mogu.post.infrastructure;

import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

@Repository
public class RecruitmentPostRepositoryAdapter implements RecruitmentPostRepository {
    private final JpaRecruitmentPostRepository repository;

    private final EntityManager entityManager;

    public RecruitmentPostRepositoryAdapter(JpaRecruitmentPostRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Override
    public void save(RecruitmentPost post) {
        try {
            entityManager.persist(RecruitmentPostMapper.toJpaEntity(post));
            entityManager.flush();
        } catch (DataAccessException | PersistenceException failure) {
            throw PostInsertException.sanitized(failure);
        }
    }

    @Override
    public Optional<RecruitmentPost> findById(UUID id) {
        return repository
                .findById(id)
                .filter(entity -> entity.deletedAt() == null)
                .map(RecruitmentPostMapper::toDomain);
    }
}
