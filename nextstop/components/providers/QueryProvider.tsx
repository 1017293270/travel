"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useEffect, useState, type ReactNode } from "react";
import { ensureCsrfToken } from "@/lib/request";

export default function QueryProvider({ children }: { children: ReactNode }) {
  const [client] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 30_000,
            gcTime: 10 * 60_000,
            retry: (attempt, error) => {
              const status =
                typeof error === "object" &&
                error !== null &&
                "response" in error &&
                typeof error.response === "object" &&
                error.response !== null &&
                "status" in error.response
                  ? Number(error.response.status)
                  : 0;
              return status >= 400 && status < 500 ? false : attempt < 2;
            },
            refetchOnWindowFocus: false,
          },
          mutations: {
            retry: false,
          },
        },
      }),
  );

  useEffect(() => {
    void ensureCsrfToken().catch(() => {
      // The first visible API action will surface a connection error with context.
    });
  }, []);

  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
