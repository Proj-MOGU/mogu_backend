package com.mogu.member.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageUploadKey;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileImageCleanupRepositoryAdapter implements ProfileImageCleanupRepository {
    private final EntityManager entityManager;

    public ProfileImageCleanupRepositoryAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void registerUpload(ProfileImageUploadKey key, MemberId memberId, Instant confirmUntil, Instant now) {
        entityManager
                .createNativeQuery("""
                    INSERT INTO member_profile_image_cleanup
                        (object_key, member_id, purpose, confirm_until, delete_after, created_at)
                    VALUES (:objectKey, :memberId, 'UPLOAD', :confirmUntil, :confirmUntil, :now)
                    """)
                .setParameter("objectKey", key.value())
                .setParameter("memberId", memberId.value())
                .setParameter("confirmUntil", confirmUntil.truncatedTo(ChronoUnit.MICROS))
                .setParameter("now", now.truncatedTo(ChronoUnit.MICROS))
                .executeUpdate();
    }

    @Override
    public boolean consumeUpload(ProfileImageUploadKey key, MemberId memberId, Instant now, Instant deleteAfter) {
        return entityManager
                        .createNativeQuery("""
                            UPDATE member_profile_image_cleanup
                            SET purpose = 'DELETE', confirm_until = NULL, delete_after = :deleteAfter
                            WHERE object_key = :objectKey AND member_id = :memberId
                                AND purpose = 'UPLOAD' AND confirm_until > :now
                            """)
                        .setParameter("objectKey", key.value())
                        .setParameter("memberId", memberId.value())
                        .setParameter("now", now.truncatedTo(ChronoUnit.MICROS))
                        .setParameter("deleteAfter", deleteAfter.truncatedTo(ChronoUnit.MICROS))
                        .executeUpdate()
                == 1;
    }

    @Override
    public void scheduleDeletion(ProfileImageKey key, MemberId memberId, Instant deleteAfter, Instant now) {
        entityManager
                .createNativeQuery("""
                    INSERT INTO member_profile_image_cleanup
                        (object_key, member_id, purpose, confirm_until, delete_after, created_at)
                    VALUES (:objectKey, :memberId, 'DELETE', NULL, :deleteAfter, :now)
                    ON CONFLICT (object_key) DO UPDATE
                    SET purpose = 'DELETE', confirm_until = NULL,
                        delete_after = LEAST(member_profile_image_cleanup.delete_after, EXCLUDED.delete_after)
                    """)
                .setParameter("objectKey", key.value())
                .setParameter("memberId", memberId.value())
                .setParameter("deleteAfter", deleteAfter.truncatedTo(ChronoUnit.MICROS))
                .setParameter("now", now.truncatedTo(ChronoUnit.MICROS))
                .executeUpdate();
    }

    @Override
    public void expediteUploads(MemberId memberId, Instant deleteAfter) {
        entityManager
                .createNativeQuery("""
                    UPDATE member_profile_image_cleanup
                    SET purpose = 'DELETE', confirm_until = NULL, delete_after = LEAST(delete_after, :deleteAfter)
                    WHERE member_id = :memberId AND purpose = 'UPLOAD'
                    """)
                .setParameter("memberId", memberId.value())
                .setParameter("deleteAfter", deleteAfter.truncatedTo(ChronoUnit.MICROS))
                .executeUpdate();
    }

    @Override
    public void postpone(String objectKey, Instant deleteAfter) {
        entityManager
                .createNativeQuery("""
                    UPDATE member_profile_image_cleanup
                    SET delete_after = GREATEST(delete_after, :deleteAfter)
                    WHERE object_key = :objectKey
                    """)
                .setParameter("objectKey", objectKey)
                .setParameter("deleteAfter", deleteAfter.truncatedTo(ChronoUnit.MICROS))
                .executeUpdate();
    }

    @Override
    public List<String> findDueKeys(Instant now, int limit) {
        List<?> keys = entityManager
                .createNativeQuery("""
                    SELECT object_key FROM member_profile_image_cleanup
                    WHERE delete_after <= :now ORDER BY delete_after, object_key
                    """, String.class)
                .setParameter("now", now.truncatedTo(ChronoUnit.MICROS))
                .setMaxResults(limit)
                .getResultList();
        return keys.stream().map(String.class::cast).toList();
    }

    @Override
    public boolean lockIfDue(String objectKey, Instant now) {
        return !entityManager
                .createNativeQuery("""
                    SELECT object_key FROM member_profile_image_cleanup
                    WHERE object_key = :objectKey AND delete_after <= :now FOR UPDATE SKIP LOCKED
                    """, String.class)
                .setParameter("objectKey", objectKey)
                .setParameter("now", now.truncatedTo(ChronoUnit.MICROS))
                .getResultList()
                .isEmpty();
    }

    @Override
    public void delete(String objectKey) {
        entityManager
                .createNativeQuery("DELETE FROM member_profile_image_cleanup WHERE object_key = :objectKey")
                .setParameter("objectKey", objectKey)
                .executeUpdate();
    }

    @Override
    public boolean isReferencedByProfile(String objectKey) {
        return (Boolean) entityManager
                .createNativeQuery("""
                    SELECT EXISTS (SELECT 1 FROM member_profile WHERE profile_image_key = :objectKey)
                    """, Boolean.class)
                .setParameter("objectKey", objectKey)
                .getSingleResult();
    }
}
