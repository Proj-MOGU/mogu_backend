package com.mogu.post.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface JpaRecruitmentPostRepository extends JpaRepository<RecruitmentPostJpaEntity, UUID> {
    // ASCII "POST": 게시글 도메인의 트랜잭션 advisory lock 이름 공간.
    int POST_LOCK_NAMESPACE = 1347375956;

    @Query(
            value = "SELECT pg_try_advisory_xact_lock(" + POST_LOCK_NAMESPACE + ", hashtext(CAST(:authorId AS text)))",
            nativeQuery = true)
    boolean tryLockAuthor(@Param("authorId") UUID authorId);

    @Query("SELECT max(post.createdAt) FROM RecruitmentPostJpaEntity post WHERE post.authorId = :authorId")
    Optional<Instant> findLatestCreatedAt(@Param("authorId") UUID authorId);

    @Query(
            value = "SELECT count(*) FROM post_recruitment WHERE author_id = :authorId AND created_at > :since",
            nativeQuery = true)
    long countCreatedSince(@Param("authorId") UUID authorId, @Param("since") Instant since);

    @Query(
            value = "SELECT count(*) FROM post_recruitment WHERE author_id = :authorId"
                    + " AND status = 'RECRUITING' AND deadline > :now AND deleted_at IS NULL",
            nativeQuery = true)
    long countRecruiting(@Param("authorId") UUID authorId, @Param("now") Instant now);

    @Query(
            value = "SELECT EXISTS (SELECT 1 FROM post_recruitment WHERE author_id = :authorId"
                    + " AND content_fingerprint = :fingerprint AND created_at > :since)",
            nativeQuery = true)
    boolean existsSameContentSince(
            @Param("authorId") UUID authorId, @Param("fingerprint") String fingerprint, @Param("since") Instant since);
}
