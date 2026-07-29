package com.nextstop.avatar;

import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
class JpaAvatarMetadataStore implements AvatarMetadataStore {
    private final MemberAvatarRepository avatars;

    JpaAvatarMetadataStore(MemberAvatarRepository avatars) {
        this.avatars = avatars;
    }

    @Override
    public Optional<AvatarMetadata> findByMemberId(UUID memberId) {
        return avatars.findByMemberId(memberId).map(JpaAvatarMetadataStore::metadata);
    }

    @Override
    public Optional<AvatarMetadata> findByAssetId(UUID assetId) {
        return avatars.findById(assetId).map(JpaAvatarMetadataStore::metadata);
    }

    @Override
    public AvatarMetadata save(AvatarMetadata metadata) {
        MemberAvatarEntity entity = avatars.findByMemberId(metadata.memberId())
                .map(existing -> {
                    existing.replaceWith(metadata);
                    return existing;
                })
                .orElseGet(() -> new MemberAvatarEntity(metadata));
        return metadata(avatars.saveAndFlush(entity));
    }

    @Override
    public void delete(UUID memberId) {
        avatars.findByMemberId(memberId).ifPresent(avatars::delete);
        avatars.flush();
    }

    private static AvatarMetadata metadata(MemberAvatarEntity entity) {
        return new AvatarMetadata(
                entity.assetId(),
                entity.memberId(),
                entity.objectKey(),
                entity.byteSize(),
                entity.checksumSha256(),
                entity.updatedAt(),
                entity.version()
        );
    }
}
