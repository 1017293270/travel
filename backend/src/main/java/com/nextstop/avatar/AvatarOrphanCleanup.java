package com.nextstop.avatar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.stream.Collectors;

@Component
final class AvatarOrphanCleanup {
    private static final Logger log =
            LoggerFactory.getLogger(AvatarOrphanCleanup.class);
    private static final Duration ORPHAN_GRACE_PERIOD = Duration.ofHours(24);

    private final MemberAvatarRepository avatars;
    private final FilesystemAvatarBlobStore blobs;
    private final Clock clock;

    @Autowired
    AvatarOrphanCleanup(
            MemberAvatarRepository avatars,
            FilesystemAvatarBlobStore blobs
    ) {
        this(avatars, blobs, Clock.systemUTC());
    }

    AvatarOrphanCleanup(
            MemberAvatarRepository avatars,
            FilesystemAvatarBlobStore blobs,
            Clock clock
    ) {
        this.avatars = avatars;
        this.blobs = blobs;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.avatar.cleanup-cron:0 25 3 * * *}")
    void deleteExpiredOrphans() {
        var referenced = avatars.findAll().stream()
                .map(MemberAvatarEntity::objectKey)
                .collect(Collectors.toUnmodifiableSet());
        int deleted = blobs.deleteUnreferencedOlderThan(
                referenced,
                clock.instant().minus(ORPHAN_GRACE_PERIOD));
        if (deleted > 0) {
            log.info("Deleted {} unreferenced avatar blobs", deleted);
        }
    }
}
