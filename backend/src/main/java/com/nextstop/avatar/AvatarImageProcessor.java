package com.nextstop.avatar;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.exif.ExifIFD0Directory;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

final class AvatarImageProcessor {
    private static final int OUTPUT_SIZE = 512;
    private static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;
    private static final int MIN_SOURCE_EDGE = 64;
    private static final int MAX_SOURCE_EDGE = 4096;
    private static final long MAX_SOURCE_PIXELS = 16_000_000L;
    private static final Set<String> ACCEPTED_TYPES = Set.of("image/jpeg", "image/png");

    ProcessedAvatar process(MemberAvatar.AvatarUpload upload) {
        if (upload.bytes().length > MAX_UPLOAD_BYTES) {
            throw AvatarException.tooLarge();
        }
        if (upload.contentType() == null
                || !ACCEPTED_TYPES.contains(upload.contentType())) {
            throw AvatarException.invalidImage();
        }
        try {
            BufferedImage source = decode(upload);

            int cropSize = Math.min(source.getWidth(), source.getHeight());
            int cropX = (source.getWidth() - cropSize) / 2;
            int cropY = (source.getHeight() - cropSize) / 2;
            BufferedImage output =
                    new BufferedImage(OUTPUT_SIZE, OUTPUT_SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = output.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, OUTPUT_SIZE, OUTPUT_SIZE);
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );
            graphics.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY
            );
            graphics.drawImage(
                    source,
                    0,
                    0,
                    OUTPUT_SIZE,
                    OUTPUT_SIZE,
                    cropX,
                    cropY,
                    cropX + cropSize,
                    cropY + cropSize,
                    null
            );
            graphics.dispose();

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (!ImageIO.write(output, "jpeg", bytes)) {
                throw AvatarException.invalidImage();
            }
            byte[] jpeg = bytes.toByteArray();
            return new ProcessedAvatar(jpeg, sha256(jpeg));
        } catch (IOException exception) {
            throw AvatarException.invalidImage();
        }
    }

    private static BufferedImage decode(MemberAvatar.AvatarUpload upload) throws IOException {
        try (ImageInputStream input =
                     ImageIO.createImageInputStream(new ByteArrayInputStream(upload.bytes()))) {
            if (input == null) {
                throw AvatarException.invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw AvatarException.invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                String actualContentType = switch (
                        reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "jpeg", "jpg" -> "image/jpeg";
                    case "png" -> "image/png";
                    default -> "";
                };
                if (!upload.contentType().equals(actualContentType)) {
                    throw AvatarException.invalidImage();
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < MIN_SOURCE_EDGE
                        || height < MIN_SOURCE_EDGE
                        || width > MAX_SOURCE_EDGE
                        || height > MAX_SOURCE_EDGE
                        || (long) width * height > MAX_SOURCE_PIXELS) {
                    throw AvatarException.invalidDimensions();
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null) {
                    throw AvatarException.invalidImage();
                }
                return applyOrientation(decoded, exifOrientation(upload.bytes()));
            } finally {
                reader.dispose();
            }
        }
    }

    private static int exifOrientation(byte[] bytes) {
        try {
            ExifIFD0Directory exif = ImageMetadataReader
                    .readMetadata(new ByteArrayInputStream(bytes))
                    .getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (exif == null) {
                return 1;
            }
            Integer orientation = exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return orientation == null ? 1 : orientation;
        } catch (ImageProcessingException | IOException invalidMetadata) {
            return 1;
        }
    }

    private static BufferedImage applyOrientation(
            BufferedImage source,
            int orientation
    ) {
        if (orientation != 3 && orientation != 6 && orientation != 8) {
            return source;
        }
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        boolean quarterTurn = orientation == 6 || orientation == 8;
        int outputWidth = quarterTurn ? sourceHeight : sourceWidth;
        int outputHeight = quarterTurn ? sourceWidth : sourceHeight;
        int imageType = source.getColorModel().hasAlpha()
                ? BufferedImage.TYPE_INT_ARGB
                : BufferedImage.TYPE_INT_RGB;
        BufferedImage oriented =
                new BufferedImage(outputWidth, outputHeight, imageType);
        Graphics2D graphics = oriented.createGraphics();
        graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY
        );
        switch (orientation) {
            case 3 -> {
                graphics.translate(sourceWidth, sourceHeight);
                graphics.rotate(Math.PI);
            }
            case 6 -> {
                graphics.translate(sourceHeight, 0);
                graphics.rotate(Math.PI / 2);
            }
            case 8 -> {
                graphics.translate(0, sourceWidth);
                graphics.rotate(-Math.PI / 2);
            }
            default -> {
                return source;
            }
        }
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        return oriented;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes)
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    record ProcessedAvatar(byte[] bytes, String checksumSha256) {}
}
