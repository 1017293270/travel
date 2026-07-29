"use client";

import axios, {
  AxiosError,
  type AxiosRequestConfig,
  type AxiosResponse,
} from "axios";

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  error?: string;
  fieldErrors?: Record<string, string[]>;
  properties?: Record<string, unknown>;
}

export interface ApiEnvelope<T> {
  data: T;
  page?: {
    nextCursor?: string | null;
    hasNext?: boolean;
    total?: number;
  };
}

export const apiClient = axios.create({
  baseURL: process.env.NEXT_PUBLIC_API_BASE_URL ?? "/api/v1",
  timeout: 12_000,
  withCredentials: true,
  withXSRFToken: true,
  headers: {
    "Content-Type": "application/json",
  },
  xsrfCookieName: "XSRF-TOKEN",
  xsrfHeaderName: "X-XSRF-TOKEN",
});

let csrfBootstrap: Promise<void> | null = null;

function hasCsrfCookie() {
  return (
    typeof document !== "undefined" &&
    document.cookie
      .split(";")
      .some((item) => item.trim().startsWith("XSRF-TOKEN="))
  );
}

export async function ensureCsrfToken(force = false) {
  if (typeof window === "undefined") return;
  if (!force && hasCsrfCookie()) return;
  if (!csrfBootstrap) {
    csrfBootstrap = apiClient
      .get("/auth/session")
      .then(() => undefined)
      .finally(() => {
        csrfBootstrap = null;
      });
  }
  await csrfBootstrap;
}

apiClient.interceptors.request.use(async (config) => {
  if (typeof document !== "undefined") {
    const requestId =
      typeof crypto.randomUUID === "function"
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
    config.headers.set("X-Request-Id", requestId);
  }
  if (
    typeof FormData !== "undefined" &&
    config.data instanceof FormData
  ) {
    // Let the browser append the multipart boundary.
    config.headers.delete("Content-Type");
  }
  const method = config.method?.toUpperCase() ?? "GET";
  const unsafe = !["GET", "HEAD", "OPTIONS", "TRACE"].includes(method);
  if (unsafe) await ensureCsrfToken();
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (
      error instanceof AxiosError &&
      error.response?.status === 401 &&
      typeof window !== "undefined" &&
      window.location.pathname.startsWith("/admin/") &&
      window.location.pathname !== "/admin/login"
    ) {
      const returnTo = `${window.location.pathname}${window.location.search}`;
      window.location.assign(
        `/admin/login?returnTo=${encodeURIComponent(returnTo)}`,
      );
    }
    return Promise.reject(error);
  },
);

export function unwrapData<T>(payload: ApiEnvelope<T> | T): T {
  if (
    payload &&
    typeof payload === "object" &&
    "data" in payload &&
    Object.keys(payload).some((key) => key === "data" || key === "page")
  ) {
    return (payload as ApiEnvelope<T>).data;
  }
  return payload as T;
}

export async function requestData<T>(
  config: AxiosRequestConfig,
): Promise<T> {
  const response = await apiClient.request<ApiEnvelope<T> | T>(config);
  return unwrapData(response.data);
}

export async function requestList<T>(
  config: AxiosRequestConfig,
): Promise<{
  items: T[];
  page?: ApiEnvelope<T[]>["page"];
  refreshStatus?: string;
}> {
  type ListContainer = {
    items?: T[];
    content?: T[];
    nextCursor?: string | null;
    hasMore?: boolean;
    hasNext?: boolean;
    total?: number;
    totalElements?: number;
    refreshStatus?: string;
  };
  const response: AxiosResponse<
    | ApiEnvelope<T[]>
    | { data: ListContainer; page?: ApiEnvelope<T[]>["page"] }
    | ListContainer
    | T[]
  > = await apiClient.request(config);
  const payload = response.data;

  if (Array.isArray(payload)) return { items: payload };
  const rawData = "data" in payload ? payload.data : payload;
  if (Array.isArray(rawData)) {
    return {
      items: rawData,
      page: "page" in payload ? payload.page : undefined,
    };
  }
  return {
    items: rawData.items ?? rawData.content ?? [],
    refreshStatus: rawData.refreshStatus,
    page:
      ("page" in payload && payload.page) ||
      rawData.nextCursor !== undefined ||
      rawData.hasMore !== undefined ||
      rawData.hasNext !== undefined ||
      rawData.total !== undefined ||
      rawData.totalElements !== undefined
        ? {
            ...("page" in payload ? payload.page : undefined),
            nextCursor: rawData.nextCursor,
            hasNext: rawData.hasNext ?? rawData.hasMore,
            total: rawData.total ?? rawData.totalElements,
          }
        : undefined,
  };
}

export function getApiError(error: unknown): string {
  if (error instanceof AxiosError) {
    const data = error.response?.data as ProblemDetail | undefined;
    if (data?.detail) return data.detail;
    if (data?.title) return data.title;
    if (data?.error) return data.error;
    if (error.code === "ECONNABORTED") return "服务响应超时，请稍后重试。";
    if (!error.response) return "暂时无法连接旅行服务，请确认 Java 后台已经启动。";
    if (error.response.status === 401) return "登录状态已失效，请重新进入。";
    if (error.response.status === 403) return "你没有执行此操作的权限。";
    if (error.response.status === 404) return "没有找到请求的内容。";
    if (error.response.status === 409) {
      return "伙伴刚刚更新了准备信息，页面已同步，请确认后再试。";
    }
    if (error.response.status === 429) return "操作有点频繁，请稍后再试。";
    if (error.response.status === 503) {
      return "该数据源尚未配置或暂时不可用。";
    }
    return `请求失败（${error.response.status}）`;
  }
  return error instanceof Error ? error.message : "发生了未知错误。";
}

export function isServiceUnavailable(error: unknown): boolean {
  return error instanceof AxiosError && error.response?.status === 503;
}
