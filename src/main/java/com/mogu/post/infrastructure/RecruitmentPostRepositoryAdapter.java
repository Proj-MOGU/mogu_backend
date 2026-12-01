package com.mogu.post.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.post.PostId;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.time.Instant;
import java.util.Optional;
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
    public boolean tryLockAuthor(MemberId authorId) {
        return repository.tryLockAuthor(authorId.value());
    }

    @Override
    public Optional<Instant> findLatestCreatedAt(MemberId authorId) {
        return repository.findLatestCreatedAt(authorId.value());
    }

    @Override
    public long countCreatedSince(MemberId authorId, Instant since) {
        return repository.countCreatedSince(authorId.value(), since);
    }

    @Override
    public long countRecruiting(MemberId authorId, Instant now) {
        return repository.countRecruiting(authorId.value(), now);
    }

    @Override
    public boolean existsSameContentSince(MemberId authorId, String fingerprint, Instant since) {
        return repository.existsSameContentSince(authorId.value(), fingerprint, since);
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
    public Optional<RecruitmentPost> findById(PostId id) {
        return repository
                .findById(id.value())
                .filter(entity -> entity.deletedAt() == null)
                .map(RecruitmentPostMapper::toDomain);
    }
}
