"use client";

import { useEffect } from "react";
import { useQueryClient, type QueryKey } from "@tanstack/react-query";
import { readinessQueryKey } from "@/lib/readiness-api";
import { queryKeys } from "@/lib/travel-api";

interface InvalidationEvent {
  resources?: string[];
}

export function useRoomEvents(code?: string | null) {
  const queryClient = useQueryClient();

  useEffect(() => {
    if (!code || typeof window === "undefined") return;
    const normalized = code.trim().toUpperCase();
    const base = process.env.NEXT_PUBLIC_API_BASE_URL ?? "/api/v1";
    const source = new EventSource(`${base}/rooms/${normalized}/events`, {
      withCredentials: true,
    });

    const invalidate = (event: MessageEvent<string>) => {
      try {
        const payload = JSON.parse(event.data) as InvalidationEvent;
        const keys = new Map<string, QueryKey>([
          ["room", queryKeys.room(normalized)],
          ["readiness", readinessQueryKey(normalized)],
          ["votes", queryKeys.votes(normalized)],
          ["match", queryKeys.match(normalized)],
          ["itineraries", queryKeys.itineraries(normalized)],
        ]);
        for (const resource of payload.resources ?? []) {
          const key = keys.get(resource);
          if (key) void queryClient.invalidateQueries({ queryKey: key });
        }
      } catch {
        // A malformed event must not take down the fallback polling path.
      }
    };

    source.addEventListener("invalidate", invalidate as EventListener);
    return () => {
      source.removeEventListener("invalidate", invalidate as EventListener);
      source.close();
    };
  }, [code, queryClient]);
}
