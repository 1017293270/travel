"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";
import { getApiError } from "@/lib/request";
import { queryKeys, roomApi } from "@/lib/travel-api";
import type { Room } from "@/lib/room-types";

export function useRoom(code: string, poll = true) {
  const normalizedCode = code.toUpperCase();
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: queryKeys.room(normalizedCode),
    queryFn: () => roomApi.get(normalizedCode),
    enabled: Boolean(normalizedCode),
    refetchInterval: (current) => {
      if (!poll) return false;
      const status = current.state.data?.status?.toLowerCase();
      return status === "ready" ? 10_000 : 4_000;
    },
  });

  const setRoom = useCallback(
    (room: Room | ((current: Room | null) => Room | null)) => {
      queryClient.setQueryData<Room | undefined>(
        queryKeys.room(normalizedCode),
        (current) => {
          const next =
            typeof room === "function" ? room(current ?? null) : room;
          return next ?? current;
        },
      );
    },
    [normalizedCode, queryClient],
  );

  const refresh = useCallback(async () => {
    await query.refetch();
  }, [query]);

  return {
    room: query.data ?? null,
    setRoom,
    loading: query.isPending,
    error: query.error ? getApiError(query.error) : null,
    refresh,
  };
}
