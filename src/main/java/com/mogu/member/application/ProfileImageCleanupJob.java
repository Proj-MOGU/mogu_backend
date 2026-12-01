package com.mogu.member.application;

import com.mogu.member.domain.ProfileImageCleanupRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "mogu.member.profile-image.cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class ProfileImageCleanupJob {
    private static final Logger log = LoggerFactory.getLogger(ProfileImageCleanupJob.class);
    private final ProfileImageCleanupRepository repository;
    private final ProfileImageCleanupService service;
    private final MemberProperties properties;
    private final Clock clock;

    public ProfileImageCleanupJob(
            ProfileImageCleanupRepository repository,
            ProfileImageCleanupService service,
            MemberProperties properties,
            @Qualifier("memberClock") Clock clock) {
        this.repository = repository;
        this.service = service;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${mogu.member.profile-image.cleanup-interval:1m}")
    public void run() {
        for (String key : repository.findDueKeys(
                clock.instant().truncatedTo(ChronoUnit.MICROS),
                properties.profileImage().cleanupBatchSize())) {
            try {
                service.cleanup(key);
            } catch (Exception exception) {
                log.warn(
                        "Profile image cleanup failed: key={}, exception={}",
                        key,
                        exception.getClass().getSimpleName());
                try {
                    service.postpone(
                            key,
                            clock.instant()
                                    .plus(properties
                                            .profileImage()
                                            .cleanupInterval()
                                            .multipliedBy(5))
                                    .truncatedTo(ChronoUnit.MICROS));
                } catch (Exception postponeFailure) {
                    log.warn(
                            "Profile image cleanup postponement failed: key={}, exception={}",
                            key,
                            postponeFailure.getClass().getSimpleName());
                }
            }
        }
    }
}
