package com.nextstop.avatar;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryAvatarMetadataStore implements AvatarMetadataStore {
    private final Map<UUID, AvatarMetadata> avatarsByAssetId = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> assetIdsByMemberId = new ConcurrentHashMap<>();

    @Override
    public Optional<AvatarMetadata> findByMemberId(UUID memberId) {
        return Optional.ofNullable(assetIdsByMemberId.get(memberId))
                .map(avatarsByAssetId::get);
    }

    @Override
    public Optional<AvatarMetadata> findByAssetId(UUID assetId) {
        return Optional.ofNullable(avatarsByAssetId.get(assetId));
    }

    @Override
    public AvatarMetadata save(AvatarMetadata metadata) {
        AvatarMetadata previous = findByMemberId(metadata.memberId()).orElse(null);
        AvatarMetadata saved = new AvatarMetadata(
                metadata.assetId(),
                metadata.memberId(),
                metadata.objectKey(),
                metadata.byteSize(),
                metadata.checksumSha256(),
                metadata.updatedAt(),
                previous == null ? 0 : previous.version() + 1
        );
        if (previous != null && !previous.assetId().equals(saved.assetId())) {
            avatarsByAssetId.remove(previous.assetId());
        }
        avatarsByAssetId.put(saved.assetId(), saved);
        assetIdsByMemberId.put(saved.memberId(), saved.assetId());
        return saved;
    }

    @Override
    public void delete(UUID memberId) {
        UUID assetId = assetIdsByMemberId.remove(memberId);
        if (assetId != null) {
            avatarsByAssetId.remove(assetId);
        }
    }
}
