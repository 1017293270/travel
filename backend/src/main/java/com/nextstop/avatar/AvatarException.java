package com.nextstop.avatar;

import com.nextstop.common.ApiException;
import org.springframework.http.HttpStatus;

final class AvatarException extends ApiException {
    private AvatarException(HttpStatus status, String message) {
        super(status, message);
    }

    static AvatarException notFound() {
        return new AvatarException(HttpStatus.NOT_FOUND, "没有找到头像");
    }

    static AvatarException invalidImage() {
        return new AvatarException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "仅支持有效的 JPEG 或 PNG 图片");
    }

    static AvatarException tooLarge() {
        return new AvatarException(HttpStatus.valueOf(413), "头像不能超过 2 MiB");
    }

    static AvatarException invalidDimensions() {
        return new AvatarException(
                HttpStatus.valueOf(422),
                "头像每条边需在 64 到 4096 像素之间，且总像素不能超过 1600 万"
        );
    }

    static AvatarException storageUnavailable() {
        return new AvatarException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "头像存储暂时不可用"
        );
    }
}
