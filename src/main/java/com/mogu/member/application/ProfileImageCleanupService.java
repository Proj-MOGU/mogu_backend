package com.mogu.member.application;

import com.mogu.common.auth.MemberId;
import com.mogu.member.domain.ProfileImageCleanupRepository;
import com.mogu.member.domain.ProfileImageKey;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileImageCleanupService {
    private static final Logger log = LoggerFactory.getLogger(ProfileImageCleanupService.class);
    private final ProfileImageCleanupRepository repository;
    private final ProfileImageStorage storage;
    private final Clock clock;

    public ProfileImageCleanupService(
            ProfileImageCleanupRepository repository,
            ProfileImageStorage storage,
            @Qualifier("memberClock") Clock clock) {
        this.repository = repository;
        this.storage = storage;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registerCopy(ProfileImageKey key, MemberId memberId, Instant deleteAfter, Instant now) {
        repository.scheduleDeletion(
                key, memberId, deleteAfter.truncatedTo(ChronoUnit.MICROS), now.truncatedTo(ChronoUnit.MICROS));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void postpone(String objectKey, Instant deleteAfter) {
        repository.postpone(objectKey, deleteAfter.truncatedTo(ChronoUnit.MICROS));
    }

    @Transactional
    public void cleanup(String objectKey) {
        if (!repository.lockIfDue(objectKey, clock.instant().truncatedTo(ChronoUnit.MICROS))) return;
        if (repository.isReferencedByProfile(objectKey)) {
            repository.delete(objectKey);
            log.warn("Referenced profile image cleanup entry removed: key={}", objectKey);
            return;
        }
        storage.delete(objectKey);
        repository.delete(objectKey);
    }
}
