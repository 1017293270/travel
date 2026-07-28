package com.nextstop.common;

import org.springframework.data.domain.Page;

import java.util.List;

public record CursorPage<T>(
        List<T> items,
        String nextCursor,
        boolean hasMore,
        String refreshStatus
) {
    public static <T> CursorPage<T> from(Page<T> page) {
        return new CursorPage<>(
                page.getContent(),
                page.hasNext() ? Integer.toString(page.getNumber() + 1) : null,
                page.hasNext(),
                null
        );
    }

    public static <T> CursorPage<T> from(Page<T> page, String refreshStatus) {
        return new CursorPage<>(
                page.getContent(),
                page.hasNext() ? Integer.toString(page.getNumber() + 1) : null,
                page.hasNext(),
                refreshStatus
        );
    }
}
