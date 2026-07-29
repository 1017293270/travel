package com.nextstop.avatar;

import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class DefaultMemberAvatar implements MemberAvatar {
    private static final Logger log =
            LoggerFactory.getLogger(DefaultMemberAvatar.class);
    private static final String JPEG_CONTENT_TYPE = "image/jpeg";
    private static final int OUTPUT_SIZE = 512;

    private final AvatarMemberships memberships;
    private final AvatarMetadataStore metadata;
    private final AvatarBlobStore blobs;
    private final Clock clock;
    private final AvatarImageProcessor images = new AvatarImageProcessor();

    @Autowired
    public DefaultMemberAvatar(
            AvatarMemberships memberships,
            AvatarMetadataStore metadata,
            AvatarBlobStore blobs
    ) {
        this(memberships, metadata, blobs, Clock.systemUTC());
    }

    DefaultMemberAvatar(
            AvatarMemberships memberships,
            AvatarMetadataStore metadata,
            AvatarBlobStore blobs,
            Clock clock
    ) {
        this.memberships = memberships;
        this.metadata = metadata;
        this.blobs = blobs;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AvatarInfo replaceOwn(
            String roomCode,
            UUID actorSessionId,
            AvatarUpload upload
    ) {
        RoomMembership membership = memberships.requireMembership(roomCode, actorSessionId);
        AvatarImageProcessor.ProcessedAvatar processed = images.process(upload);
        AvatarMetadata previous =
                metadata.findByMemberId(membership.actorMemberId()).orElse(null);
        UUID assetId = previous == null ? UUID.randomUUID() : previous.assetId();
        String objectKey = blobs.put(assetId, processed.bytes());
        AvatarMetadata saved = metadata.save(new AvatarMetadata(
                assetId,
                membership.actorMemberId(),
                objectKey,
                processed.bytes().length,
                processed.checksumSha256(),
                clock.instant(),
                0
        ));
        if (previous != null) {
            deleteBlobAfterCommit(previous.objectKey());
        }
        return info(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public AvatarContent read(
            UUID assetId,
            UUID viewerSessionId
    ) {
        AvatarMetadata found = metadata.findByAssetId(assetId)
                .orElseThrow(AvatarException::notFound);
        memberships.requireCanRead(found.memberId(), viewerSessionId);
        return new AvatarContent(info(found), blobs.get(found.objectKey()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, AvatarInfo> listForRoom(
            String roomCode,
            UUID viewerSessionId
    ) {
        RoomMembership membership =
                memberships.requireMembership(roomCode, viewerSessionId);
        Map<UUID, AvatarInfo> result = new LinkedHashMap<>();
        membership.memberIds().forEach(memberId ->
                metadata.findByMemberId(memberId)
                        .ifPresent(avatar -> result.put(memberId, info(avatar))));
        return Map.copyOf(result);
    }

    @Override
    @Transactional
    public void deleteOwn(String roomCode, UUID actorSessionId) {
        RoomMembership membership = memberships.requireMembership(roomCode, actorSessionId);
        metadata.findByMemberId(membership.actorMemberId()).ifPresent(existing -> {
            metadata.delete(existing.memberId());
            deleteBlobAfterCommit(existing.objectKey());
        });
    }

    private void deleteBlobAfterCommit(String objectKey) {
        Runnable delete = () -> {
            try {
                blobs.delete(objectKey);
            } catch (RuntimeException exception) {
                // The scheduled orphan cleanup will retry after its grace period.
                log.warn("Could not delete superseded avatar blob {}", objectKey);
            }
        };
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            delete.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        delete.run();
                    }
                });
    }

    private static AvatarInfo info(AvatarMetadata avatar) {
        return new AvatarInfo(
                avatar.assetId(),
                avatar.memberId(),
                "/api/v1/member-avatars/" + avatar.assetId() + "?v=" + avatar.version(),
                JPEG_CONTENT_TYPE,
                avatar.byteSize(),
                OUTPUT_SIZE,
                OUTPUT_SIZE,
                avatar.checksumSha256(),
                avatar.updatedAt(),
                avatar.version()
        );
    }
}
