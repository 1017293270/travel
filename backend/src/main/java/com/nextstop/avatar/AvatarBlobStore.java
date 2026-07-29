package com.nextstop.avatar;

import java.util.UUID;

public interface AvatarBlobStore {
    String put(UUID assetId, byte[] jpeg);

    byte[] get(String objectKey);

    void delete(String objectKey);
}
