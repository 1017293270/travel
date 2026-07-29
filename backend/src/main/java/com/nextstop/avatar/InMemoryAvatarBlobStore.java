package com.nextstop.avatar;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryAvatarBlobStore implements AvatarBlobStore {
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

    @Override
    public String put(UUID assetId, byte[] jpeg) {
        String objectKey = assetId + "/" + UUID.randomUUID() + ".jpg";
        objects.put(objectKey, jpeg.clone());
        return objectKey;
    }

    @Override
    public byte[] get(String objectKey) {
        byte[] bytes = objects.get(objectKey);
        if (bytes == null) {
            throw AvatarException.notFound();
        }
        return bytes.clone();
    }

    @Override
    public void delete(String objectKey) {
        objects.remove(objectKey);
    }

    int storedObjectCount() {
        return objects.size();
    }
}
