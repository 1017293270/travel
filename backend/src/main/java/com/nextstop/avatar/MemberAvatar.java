package com.nextstop.avatar;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface MemberAvatar {
    AvatarInfo replaceOwn(String roomCode, UUID actorSessionId, AvatarUpload upload);

    AvatarContent read(UUID assetId, UUID viewerSessionId);

    Map<UUID, AvatarInfo> listForRoom(String roomCode, UUID viewerSessionId);

    void deleteOwn(String roomCode, UUID actorSessionId);

    record AvatarUpload(String contentType, byte[] bytes) {
        public AvatarUpload {
            bytes = bytes == null ? new byte[0] : bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    record AvatarInfo(
            UUID assetId,
            UUID memberId,
            String avatarUrl,
            String contentType,
            long byteSize,
            int width,
            int height,
            String checksumSha256,
            Instant updatedAt,
            long version
    ) {}

    record AvatarContent(AvatarInfo info, byte[] bytes) {
        public AvatarContent {
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }
}
