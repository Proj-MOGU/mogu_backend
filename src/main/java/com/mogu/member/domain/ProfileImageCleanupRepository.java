package com.mogu.member.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.List;

public interface ProfileImageCleanupRepository {
    void registerUpload(ProfileImageUploadKey key, MemberId memberId, Instant confirmUntil, Instant now);

    boolean consumeUpload(ProfileImageUploadKey key, MemberId memberId, Instant now, Instant deleteAfter);

    void scheduleDeletion(ProfileImageKey key, MemberId memberId, Instant deleteAfter, Instant now);

    void expediteUploads(MemberId memberId, Instant deleteAfter);

    void postpone(String objectKey, Instant deleteAfter);

    List<String> findDueKeys(Instant now, int limit);

    boolean lockIfDue(String objectKey, Instant now);

    void delete(String objectKey);

    boolean isReferencedByProfile(String objectKey);
}
