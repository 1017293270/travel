package com.nextstop.avatar;

import com.nextstop.common.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilesystemAvatarBlobStoreTest {
    @TempDir
    Path storageRoot;

    @Test
    void filesystemAdapterRoundTripsAndDeletesAnAvatarBlob() {
        AvatarBlobStore store = new FilesystemAvatarBlobStore(storageRoot);
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, 1, 2, 3, (byte) 0xff, (byte) 0xd9};
        UUID assetId = UUID.fromString("20000000-0000-4000-8000-000000000001");

        String objectKey = store.put(assetId, jpeg);

        assertThat(store.get(objectKey)).containsExactly(jpeg);

        store.delete(objectKey);

        assertThatThrownBy(() -> store.get(objectKey))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void cleanupOnlyDeletesOldUnreferencedBlobs() throws Exception {
        FilesystemAvatarBlobStore store =
                new FilesystemAvatarBlobStore(storageRoot);
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xd9};
        String referenced = store.put(UUID.randomUUID(), jpeg);
        String orphan = store.put(UUID.randomUUID(), jpeg);
        Files.setLastModifiedTime(
                storageRoot.resolve(orphan),
                FileTime.from(Instant.now().minus(25, ChronoUnit.HOURS)));

        int deleted = store.deleteUnreferencedOlderThan(
                Set.of(referenced),
                Instant.now().minus(24, ChronoUnit.HOURS));

        assertThat(deleted).isEqualTo(1);
        assertThat(store.get(referenced)).containsExactly(jpeg);
        assertThatThrownBy(() -> store.get(orphan))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
