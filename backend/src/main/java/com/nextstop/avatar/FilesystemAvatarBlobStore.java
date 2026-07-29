package com.nextstop.avatar;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Component
public final class FilesystemAvatarBlobStore implements AvatarBlobStore {
    private final Path storageRoot;

    @Autowired
    public FilesystemAvatarBlobStore(
            @Value("${app.avatar.storage-root:/data/avatars}") String storageRoot
    ) {
        this(Path.of(storageRoot));
    }

    public FilesystemAvatarBlobStore(Path storageRoot) {
        this.storageRoot = storageRoot.toAbsolutePath().normalize();
    }

    @Override
    public String put(UUID assetId, byte[] jpeg) {
        String objectKey = assetId + "/" + UUID.randomUUID() + ".jpg";
        Path target = resolve(objectKey);
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), ".avatar-", ".tmp");
            Files.write(temporary, jpeg);
            try {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return objectKey;
        } catch (IOException exception) {
            throw AvatarException.storageUnavailable();
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // The failed temporary upload is outside the public avatar namespace.
                }
            }
        }
    }

    @Override
    public byte[] get(String objectKey) {
        Path target = resolve(objectKey);
        if (!Files.isRegularFile(target)) {
            throw AvatarException.notFound();
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException exception) {
            throw AvatarException.storageUnavailable();
        }
    }

    @Override
    public void delete(String objectKey) {
        Path target = resolve(objectKey);
        try {
            Files.deleteIfExists(target);
            Path parent = target.getParent();
            if (parent != null && !parent.equals(storageRoot)) {
                try {
                    Files.deleteIfExists(parent);
                } catch (IOException ignored) {
                    // Another current object can legitimately keep the asset directory non-empty.
                }
            }
        } catch (IOException exception) {
            throw AvatarException.storageUnavailable();
        }
    }

    int deleteUnreferencedOlderThan(
            Set<String> referencedObjectKeys,
            Instant cutoff
    ) {
        if (!Files.isDirectory(storageRoot)) {
            return 0;
        }
        Set<String> referenced = Set.copyOf(referencedObjectKeys);
        int deleted = 0;
        try (var paths = Files.walk(storageRoot)) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                String objectKey = storageRoot.relativize(path)
                        .toString()
                        .replace('\\', '/');
                if (referenced.contains(objectKey)
                        || !Files.getLastModifiedTime(path).toInstant().isBefore(cutoff)) {
                    continue;
                }
                Files.deleteIfExists(path);
                deleted += 1;
                Path parent = path.getParent();
                if (parent != null && !parent.equals(storageRoot)) {
                    try {
                        Files.deleteIfExists(parent);
                    } catch (IOException ignored) {
                        // Another object can legitimately keep the directory non-empty.
                    }
                }
            }
            return deleted;
        } catch (IOException exception) {
            throw AvatarException.storageUnavailable();
        }
    }

    private Path resolve(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw AvatarException.notFound();
        }
        Path relative;
        try {
            relative = Path.of(objectKey);
        } catch (RuntimeException invalidPath) {
            throw AvatarException.notFound();
        }
        if (relative.isAbsolute()) {
            throw AvatarException.notFound();
        }
        Path resolved = storageRoot.resolve(relative).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw AvatarException.notFound();
        }
        return resolved;
    }
}
