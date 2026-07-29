package com.nextstop.avatar;

import com.nextstop.auth.SessionService;
import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiResponse;
import com.nextstop.room.RoomEventHub;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class MemberAvatarController {
    private final MemberAvatar avatars;
    private final SessionService sessions;
    private final RoomEventHub events;
    private final AvatarMemberships memberships;
    private final AvatarUploadRateLimiter rateLimiter;

    public MemberAvatarController(
            MemberAvatar avatars,
            SessionService sessions,
            RoomEventHub events,
            AvatarMemberships memberships,
            AvatarUploadRateLimiter rateLimiter
    ) {
        this.avatars = avatars;
        this.sessions = sessions;
        this.events = events;
        this.memberships = memberships;
        this.rateLimiter = rateLimiter;
    }

    @PutMapping(
            value = "/rooms/{code}/members/me/avatar",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    ApiResponse<MemberAvatar.AvatarInfo> replaceOwn(
            @PathVariable String code,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        rateLimiter.requireAllowed(
                memberships.requireMembership(code, session.getId()).actorMemberId());
        try {
            MemberAvatar.AvatarInfo saved = avatars.replaceOwn(
                    code,
                    session.getId(),
                    new MemberAvatar.AvatarUpload(file.getContentType(), file.getBytes())
            );
            events.publishAfterCommit(code, "room", "readiness");
            return ApiResponse.of(saved);
        } catch (IOException exception) {
            throw AvatarException.invalidImage();
        }
    }

    @DeleteMapping("/rooms/{code}/members/me/avatar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteOwn(
            @PathVariable String code,
            HttpServletRequest request
    ) {
        avatars.deleteOwn(code, sessions.current(request).getId());
        events.publishAfterCommit(code, "room", "readiness");
    }

    @GetMapping("/member-avatars/{assetId}")
    ResponseEntity<byte[]> read(
            @PathVariable UUID assetId,
            @RequestParam(name = "v", required = false) Long ignoredVersion,
            HttpServletRequest request
    ) {
        MemberAvatar.AvatarContent avatar =
                avatars.read(assetId, sessions.current(request).getId());
        String etag =
                "\"avatar-" + avatar.info().assetId() + "-" + avatar.info().version() + "\"";
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .cacheControl(CacheControl.maxAge(
                            Duration.ofDays(365)).cachePrivate().immutable())
                    .header(HttpHeaders.ETAG, etag)
                    .header(HttpHeaders.VARY, HttpHeaders.COOKIE)
                    .build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .contentLength(avatar.bytes().length)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable())
                .header(
                        HttpHeaders.ETAG,
                        etag
                )
                .header(HttpHeaders.VARY, HttpHeaders.COOKIE)
                .body(avatar.bytes());
    }
}
