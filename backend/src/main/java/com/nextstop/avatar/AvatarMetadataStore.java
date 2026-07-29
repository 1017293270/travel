package com.nextstop.avatar;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface AvatarMetadataStore {
    Optional<AvatarMetadata> findByMemberId(UUID memberId);

    Optional<AvatarMetadata> findByAssetId(UUID assetId);

    AvatarMetadata save(AvatarMetadata metadata);

    void delete(UUID memberId);
}

record AvatarMetadata(
        UUID assetId,
        UUID memberId,
        String objectKey,
        long byteSize,
        String checksumSha256,
        Instant updatedAt,
        long version
) {}
