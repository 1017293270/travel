package com.nextstop.avatar;

import com.nextstop.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberAvatarTest {
    private static final UUID OWNER_SESSION = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OWNER_MEMBER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID FRIEND_SESSION = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID FRIEND_MEMBER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID OTHER_SESSION = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID OTHER_MEMBER = UUID.fromString("10000000-0000-0000-0000-000000000003");
    private static final String ROOM_CODE = "TRIP01";
    private static final String OTHER_ROOM_CODE = "TRIP02";

    private InMemoryAvatarBlobStore blobs;
    private MemberAvatar avatars;

    @BeforeEach
    void setUp() {
        blobs = new InMemoryAvatarBlobStore();
        avatars = new DefaultMemberAvatar(
                new StubMemberships(Map.of(
                        ROOM_CODE,
                        Map.of(
                                OWNER_SESSION, OWNER_MEMBER,
                                FRIEND_SESSION, FRIEND_MEMBER
                        ),
                        OTHER_ROOM_CODE,
                        Map.of(
                                OTHER_SESSION, OTHER_MEMBER
                        )
                )),
                new InMemoryAvatarMetadataStore(),
                blobs,
                Clock.fixed(Instant.parse("2026-07-29T08:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void memberCanReplaceAndReadOwnAvatarAsA512PixelJpeg() throws Exception {
        MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 800, 600))
        );

        MemberAvatar.AvatarContent loaded =
                avatars.read(saved.assetId(), OWNER_SESSION);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(loaded.bytes()));

        assertThat(saved.memberId()).isEqualTo(OWNER_MEMBER);
        assertThat(saved.assetId()).isNotEqualTo(OWNER_MEMBER);
        assertThat(saved.assetId().version()).isEqualTo(4);
        assertThat(saved.avatarUrl()).isEqualTo(
                "/api/v1/member-avatars/" + saved.assetId() + "?v=" + saved.version()
        );
        assertThat(saved.contentType()).isEqualTo("image/jpeg");
        assertThat(saved.checksumSha256()).isEqualTo(HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(loaded.bytes())
        ));
        assertThat(decoded.getWidth()).isEqualTo(512);
        assertThat(decoded.getHeight()).isEqualTo(512);
        assertThat(loaded.bytes()).startsWith((byte) 0xff, (byte) 0xd8);
    }

    @Test
    void memberCanDeleteOwnAvatar() throws IOException {
        MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/jpeg", image("jpeg", 600, 600))
        );

        avatars.deleteOwn(ROOM_CODE, OWNER_SESSION);

        assertThatThrownBy(() -> avatars.read(saved.assetId(), OWNER_SESSION))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void replacingAnAvatarRemovesTheObsoleteBlob() throws IOException {
        avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 700, 500))
        );

        avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/jpeg", image("jpeg", 500, 700))
        );

        assertThat(blobs.storedObjectCount()).isEqualTo(1);
    }

    @Test
    void unsupportedDeclaredImageTypeIsRejected() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/gif", image("png", 512, 512))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    }

    @Test
    void missingDeclaredImageTypeIsRejected() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload(null, image("png", 512, 512))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    }

    @Test
    void declaredTypeMustMatchTheActualImageFormat() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("jpeg", 512, 512))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
    }

    @Test
    void imagesLargerThanTwoMebibytesAreRejectedBeforeDecoding() {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", new byte[2 * 1024 * 1024 + 1])
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status().value()).isEqualTo(413));
    }

    @Test
    void sourceImageMustHaveAtLeast64PixelsOnEachEdge() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 63, 256))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status().value()).isEqualTo(422));
    }

    @Test
    void sourceImageCannotExceed4096PixelsOnEitherEdge() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 4097, 64))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status().value()).isEqualTo(422));
    }

    @Test
    void sourceImageCannotExceedSixteenMillionPixels() throws IOException {
        assertThatThrownBy(() -> avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", pngHeader(4001, 4000))
        )).isInstanceOfSatisfying(ApiException.class, exception ->
                assertThat(exception.status().value()).isEqualTo(422));
    }

    @Test
    void anotherMemberOfTheSameRoomCanReadTheAvatar() throws IOException {
        MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 512, 512))
        );

        MemberAvatar.AvatarContent loaded = avatars.read(saved.assetId(), FRIEND_SESSION);

        assertThat(loaded.info().assetId()).isEqualTo(saved.assetId());
        assertThat(loaded.bytes()).isNotEmpty();
    }

    @Test
    void aMemberOfAnotherRoomGetsNotFoundForTheAsset() throws IOException {
        MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 512, 512))
        );

        assertThatThrownBy(() -> avatars.read(saved.assetId(), OTHER_SESSION))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void replacementKeepsTheAssetIdAndAdvancesTheCacheVersion() throws IOException {
        MemberAvatar.AvatarInfo first = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 512, 512))
        );

        MemberAvatar.AvatarInfo second = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/jpeg", image("jpeg", 512, 512))
        );

        assertThat(second.assetId()).isEqualTo(first.assetId());
        assertThat(second.version()).isEqualTo(first.version() + 1);
        assertThat(second.avatarUrl()).endsWith("?v=" + second.version());
    }

    @Test
    void roomListingReturnsOnlyAvatarsFromTheAuthenticatedMembersRoom() throws IOException {
        MemberAvatar.AvatarInfo ownerAvatar = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 512, 512))
        );
        MemberAvatar.AvatarInfo friendAvatar = avatars.replaceOwn(
                ROOM_CODE,
                FRIEND_SESSION,
                new MemberAvatar.AvatarUpload("image/jpeg", image("jpeg", 512, 512))
        );
        avatars.replaceOwn(
                OTHER_ROOM_CODE,
                OTHER_SESSION,
                new MemberAvatar.AvatarUpload("image/png", image("png", 512, 512))
        );

        Map<UUID, MemberAvatar.AvatarInfo> roomAvatars =
                avatars.listForRoom(ROOM_CODE, FRIEND_SESSION);

        assertThat(roomAvatars).containsOnlyKeys(OWNER_MEMBER, FRIEND_MEMBER);
        assertThat(roomAvatars.get(OWNER_MEMBER).assetId()).isEqualTo(ownerAvatar.assetId());
        assertThat(roomAvatars.get(FRIEND_MEMBER).assetId()).isEqualTo(friendAvatar.assetId());
    }

    @Test
    void exifOrientationSixRotatesClockwiseBeforeCenterCropping() throws Exception {
        MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                ROOM_CODE,
                OWNER_SESSION,
                new MemberAvatar.AvatarUpload("image/jpeg", jpegWithExifOrientation(6))
        );

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(
                avatars.read(saved.assetId(), OWNER_SESSION).bytes()
        ));
        Color top = new Color(decoded.getRGB(256, 100));
        Color bottom = new Color(decoded.getRGB(256, 412));

        assertThat(top.getRed()).isGreaterThan(180);
        assertThat(top.getBlue()).isLessThan(100);
        assertThat(bottom.getBlue()).isGreaterThan(180);
        assertThat(bottom.getRed()).isLessThan(100);
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(44, 74, 69));
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return output.toByteArray();
    }

    private static byte[] pngHeader(int width, int height) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(output);
        data.writeLong(0x89504E470D0A1A0AL);
        byte[] ihdr = new byte[13];
        ihdr[0] = (byte) (width >>> 24);
        ihdr[1] = (byte) (width >>> 16);
        ihdr[2] = (byte) (width >>> 8);
        ihdr[3] = (byte) width;
        ihdr[4] = (byte) (height >>> 24);
        ihdr[5] = (byte) (height >>> 16);
        ihdr[6] = (byte) (height >>> 8);
        ihdr[7] = (byte) height;
        ihdr[8] = 8;
        ihdr[9] = 2;
        writePngChunk(data, "IHDR", ihdr);
        writePngChunk(data, "IEND", new byte[0]);
        return output.toByteArray();
    }

    private static byte[] jpegWithExifOrientation(int orientation) throws IOException {
        BufferedImage image = new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, 60, 80);
        graphics.setColor(Color.BLUE);
        graphics.fillRect(60, 0, 60, 80);
        graphics.dispose();
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", jpeg);
        byte[] original = jpeg.toByteArray();
        byte[] exif = exifOrientationSegment(orientation);
        ByteArrayOutputStream oriented = new ByteArrayOutputStream();
        oriented.write(original, 0, 2);
        oriented.write(exif);
        oriented.write(original, 2, original.length - 2);
        return oriented.toByteArray();
    }

    private static byte[] exifOrientationSegment(int orientation) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(payload);
        data.writeBytes("Exif");
        data.writeShort(0);
        data.writeBytes("II");
        data.writeByte(42);
        data.writeByte(0);
        data.write(new byte[]{8, 0, 0, 0});
        data.write(new byte[]{1, 0});
        data.write(new byte[]{0x12, 0x01});
        data.write(new byte[]{3, 0});
        data.write(new byte[]{1, 0, 0, 0});
        data.write(new byte[]{(byte) orientation, 0, 0, 0});
        data.write(new byte[]{0, 0, 0, 0});

        byte[] exifPayload = payload.toByteArray();
        ByteArrayOutputStream segment = new ByteArrayOutputStream();
        DataOutputStream marker = new DataOutputStream(segment);
        marker.writeByte(0xff);
        marker.writeByte(0xe1);
        marker.writeShort(exifPayload.length + 2);
        marker.write(exifPayload);
        return segment.toByteArray();
    }

    private static void writePngChunk(
            DataOutputStream output,
            String type,
            byte[] payload
    ) throws IOException {
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        output.writeInt(payload.length);
        output.write(typeBytes);
        output.write(payload);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(payload);
        output.writeInt((int) crc.getValue());
    }

    private record StubMemberships(
            Map<String, Map<UUID, UUID>> rooms
    ) implements AvatarMemberships {
        @Override
        public RoomMembership requireMembership(String roomCode, UUID sessionId) {
            Map<UUID, UUID> members = rooms.get(roomCode);
            if (members == null || !members.containsKey(sessionId)) {
                throw AvatarException.notFound();
            }
            return new RoomMembership(members.get(sessionId), Set.copyOf(members.values()));
        }

        @Override
        public void requireCanRead(UUID targetMemberId, UUID viewerSessionId) {
            boolean sameRoom = rooms.values().stream().anyMatch(members ->
                    members.containsValue(targetMemberId)
                            && members.containsKey(viewerSessionId));
            if (!sameRoom) {
                throw AvatarException.notFound();
            }
        }
    }
}
