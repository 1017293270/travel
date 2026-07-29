package com.nextstop.avatar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "member_avatar")
class MemberAvatarEntity {
    @Id
    @Column(name = "asset_id", nullable = false)
    private UUID assetId;

    @Column(name = "member_id", nullable = false, unique = true)
    private UUID memberId;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(name = "content_type", nullable = false, length = 80)
    private String contentType;

    @Column(name = "byte_size", nullable = false)
    private long byteSize;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected MemberAvatarEntity() {}

    MemberAvatarEntity(AvatarMetadata metadata) {
        this.assetId = metadata.assetId();
        this.memberId = metadata.memberId();
        this.objectKey = metadata.objectKey();
        this.contentType = "image/jpeg";
        this.byteSize = metadata.byteSize();
        this.width = 512;
        this.height = 512;
        this.checksumSha256 = metadata.checksumSha256();
        this.createdAt = metadata.updatedAt();
        this.updatedAt = metadata.updatedAt();
    }

    UUID assetId() {
        return assetId;
    }

    UUID memberId() {
        return memberId;
    }

    String objectKey() {
        return objectKey;
    }

    long byteSize() {
        return byteSize;
    }

    String checksumSha256() {
        return checksumSha256;
    }

    Instant updatedAt() {
        return updatedAt;
    }

    long version() {
        return version;
    }

    void replaceWith(AvatarMetadata metadata) {
        if (!assetId.equals(metadata.assetId()) || !memberId.equals(metadata.memberId())) {
            throw new IllegalArgumentException("Avatar identity cannot change");
        }
        objectKey = metadata.objectKey();
        byteSize = metadata.byteSize();
        checksumSha256 = metadata.checksumSha256();
        updatedAt = metadata.updatedAt();
    }
}
