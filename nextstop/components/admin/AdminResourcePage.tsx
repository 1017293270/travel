"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  ArrowUpRight,
  Check,
  CircleAlert,
  LoaderCircle,
  RefreshCw,
  Search,
  ShieldCheck,
  Sparkles,
  X,
} from "lucide-react";
import AdminShell from "./AdminShell";
import { EmptyState, ErrorState, LoadingState } from "@/components/data/DataState";
import { getApiError } from "@/lib/request";
import { adminApi, queryKeys } from "@/lib/travel-api";

export interface AdminColumn {
  key: string;
  label: string;
  width?: string;
}

export default function AdminResourcePage({
  resource,
  queryResource,
  queryParams,
  title,
  description,
  columns,
  refreshable = false,
  reviewable = false,
  retryable = false,
  verifiable = false,
}: {
  resource: string;
  queryResource?: string;
  queryParams?: Record<string, unknown>;
  title: string;
  description: string;
  columns: AdminColumn[];
  refreshable?: boolean;
  reviewable?: boolean;
  retryable?: boolean;
  verifiable?: boolean;
}) {
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const [cursor, setCursor] = useState("0");
  const [notice, setNotice] = useState<string | null>(null);
  const listResource = queryResource ?? resource;
  const supportsSearch = ["cities", "places"].includes(listResource);
  const query = useQuery({
    queryKey: [
      ...queryKeys.admin(listResource),
      queryParams ?? {},
      cursor,
      search.trim(),
    ],
    queryFn: () =>
      adminApi.list<JsonRecord>(listResource, {
        ...queryParams,
        cursor,
        size: 30,
        ...(supportsSearch && search.trim() ? { q: search.trim() } : {}),
      }),
    retry: false,
  });
  const action = useMutation({
    mutationFn: async ({
      id,
      type,
    }: {
      id: string;
      type: "refresh" | "verify" | "publish" | "disable" | "retry";
    }) => {
      if (type === "retry") return adminApi.retryJob(id);
      if (type === "verify") return adminApi.verifyPlace(id);
      if (type === "publish") return adminApi.review(id, "PUBLISHED");
      if (type === "disable") return adminApi.review(id, "DISABLED");
      return adminApi.refresh(resource === "cities" ? "cities" : "places", id);
    },
    onSuccess: async (_data, variables) => {
      setNotice(
        variables.type === "verify"
          ? "AI 联网核验已排队；完成后会显示摘要与可信引用。"
          : "操作已提交，列表会在后台状态更新后刷新。",
      );
      await queryClient.invalidateQueries({
        queryKey: queryKeys.admin(listResource),
      });
    },
    onError: (error) => setNotice(getApiError(error)),
  });

  const rows = useMemo(() => {
    const source = query.data?.items ?? [];
    const keyword = search.trim().toLowerCase();
    if (!keyword) return source;
    return source.filter((row) =>
      Object.values(row).some((value) =>
        String(value ?? "")
          .toLowerCase()
          .includes(keyword),
      ),
    );
  }, [query.data?.items, search]);

  return (
    <AdminShell
      title={title}
      description={description}
      actions={
        supportsSearch ? (
          <label className="flex w-full items-center gap-2 rounded-full border border-line bg-paper px-4 py-2.5 shadow-sm md:w-72">
            <Search size={14} className="text-ink-faint" />
            <input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setCursor("0");
              }}
              placeholder="搜索全部记录"
              className="min-w-0 flex-1 bg-transparent text-[12px] outline-none placeholder:text-ink-faint"
            />
          </label>
        ) : null
      }
    >
      {notice && (
        <p
          className="mb-5 rounded-xl border border-[#DCE1DA] bg-paper px-4 py-3 text-[12px] text-ink-soft"
          role="status"
        >
          {notice}
        </p>
      )}
      {query.isPending ? (
        <LoadingState label={`正在读取${title}…`} />
      ) : query.error ? (
        <ErrorState
          title={`${title}暂时不可用`}
          message={getApiError(query.error)}
          onRetry={() => void query.refetch()}
        />
      ) : rows.length === 0 ? (
        <EmptyState
          title={search ? "没有符合筛选条件的记录" : "目前还没有记录"}
          description={
            search
              ? "调整关键词后再试。"
              : "数据接入或同步任务完成后，记录会出现在这里。"
          }
        />
      ) : (
        <div className="overflow-hidden rounded-2xl border border-[#DCE1DA] bg-paper shadow-sm">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[860px] border-collapse text-left">
              <thead>
                <tr className="border-b border-line bg-[#F7F8F5]">
                  {columns.map((column) => (
                    <th
                      key={column.key}
                      style={{ width: column.width }}
                      className="px-5 py-3.5 text-[10px] font-[600] tracking-[0.12em] text-ink-faint"
                    >
                      {column.label}
                    </th>
                  ))}
                  {(refreshable || reviewable || retryable || verifiable) && (
                    <th className="px-5 py-3.5 text-right text-[10px] font-[600] tracking-[0.12em] text-ink-faint">
                      操作
                    </th>
                  )}
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {rows.map((row, index) => {
                  const id = String(row.id ?? row.jobId ?? index);
                  return (
                    <tr key={id} className="transition-colors hover:bg-[#F9FAF7]">
                      {columns.map((column) => (
                        <td
                          key={column.key}
                          className="max-w-[320px] px-5 py-4 text-[12px] text-ink-soft"
                        >
                          <Cell
                            column={column.key}
                            value={getNestedValue(row, column.key)}
                          />
                        </td>
                      ))}
                      {(refreshable || reviewable || retryable || verifiable) && (
                        <td className="px-5 py-4">
                          <div className="flex justify-end gap-2">
                            {refreshable && (
                              <ActionButton
                                label="刷新"
                                icon={RefreshCw}
                                loading={action.isPending}
                                onClick={() =>
                                  action.mutate({ id, type: "refresh" })
                                }
                              />
                            )}
                            {verifiable && (
                              <ActionButton
                                label="AI 核验"
                                icon={Sparkles}
                                loading={action.isPending}
                                onClick={() =>
                                  action.mutate({ id, type: "verify" })
                                }
                              />
                            )}
                            {retryable &&
                              String(row.status ?? "").toUpperCase() ===
                                "NEEDS_MANUAL_RETRY" && (
                              <ActionButton
                                label="重试"
                                icon={RefreshCw}
                                loading={action.isPending}
                                onClick={() =>
                                  action.mutate({ id, type: "retry" })
                                }
                              />
                            )}
                            {reviewable && (
                              <>
                                <ActionButton
                                  label="发布"
                                  icon={Check}
                                  loading={action.isPending}
                                  onClick={() =>
                                    action.mutate({ id, type: "publish" })
                                  }
                                />
                                <ActionButton
                                  label="停用"
                                  icon={X}
                                  loading={action.isPending}
                                  onClick={() =>
                                    action.mutate({ id, type: "disable" })
                                  }
                                />
                              </>
                            )}
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <footer className="flex items-center justify-between gap-4 border-t border-line px-5 py-3 text-[11px] text-ink-faint">
            <span>
              显示 {rows.length} 条
              {typeof query.data?.total === "number"
                ? ` / 共 ${query.data.total} 条`
                : ""}
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={Number(cursor) <= 0 || query.isFetching}
                onClick={() =>
                  setCursor(String(Math.max(0, Number(cursor) - 1)))
                }
                className="rounded-full border border-line px-3 py-1.5 disabled:opacity-35"
              >
                上一页
              </button>
              <span>第 {Number(cursor) + 1} 页</span>
              <button
                type="button"
                disabled={!query.data?.hasNext || query.isFetching}
                onClick={() =>
                  setCursor(query.data?.nextCursor ?? String(Number(cursor) + 1))
                }
                className="rounded-full border border-line px-3 py-1.5 disabled:opacity-35"
              >
                下一页
              </button>
              <button
                type="button"
                onClick={() => void query.refetch()}
                className="inline-flex items-center gap-1.5 px-2"
              >
                <RefreshCw size={12} />
                刷新
              </button>
            </div>
          </footer>
        </div>
      )}
    </AdminShell>
  );
}

type JsonRecord = Record<string, unknown>;

function Cell({ column, value }: { column: string; value: unknown }) {
  if (/status|state|healthy|configured/i.test(column)) {
    const text = String(value ?? "UNKNOWN").toUpperCase();
    const positive =
      ["PUBLISHED", "SUCCEEDED", "HEALTHY", "ACTIVE", "TRUE"].includes(text);
    const warning = ["NEEDS_REVIEW", "QUEUED", "RUNNING", "FALSE"].includes(text);
    return (
      <span
        className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[10px] ${
          positive
            ? "bg-ok/10 text-ok"
            : warning
              ? "bg-[#D99B28]/10 text-[#966816]"
              : "bg-seal/10 text-seal"
        }`}
      >
        {positive ? (
          <ShieldCheck size={11} />
        ) : (
          <CircleAlert size={11} />
        )}
        {formatStatus(text)}
      </span>
    );
  }
  if (/url/i.test(column) && typeof value === "string") {
    return (
      <a
        href={value}
        target="_blank"
        rel="noreferrer"
        className="inline-flex items-center gap-1 text-dai hover:underline"
      >
        打开链接
        <ArrowUpRight size={11} />
      </a>
    );
  }
  if (/at$|time|date/i.test(column) && typeof value === "string") {
    const date = new Date(value);
    return Number.isFinite(date.getTime())
      ? new Intl.DateTimeFormat("zh-CN", {
          month: "2-digit",
          day: "2-digit",
          hour: "2-digit",
          minute: "2-digit",
        }).format(date)
      : value;
  }
  if (Array.isArray(value)) return value.join("、") || "—";
  if (value && typeof value === "object") return JSON.stringify(value);
  return value === null || value === undefined || value === "" ? "—" : String(value);
}

function ActionButton({
  label,
  icon: Icon,
  loading,
  onClick,
}: {
  label: string;
  icon: typeof RefreshCw;
  loading: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      disabled={loading}
      onClick={onClick}
      title={label}
      className="inline-flex items-center gap-1.5 rounded-full border border-line px-3 py-1.5 text-[11px] text-ink-soft transition-colors hover:border-ink-faint disabled:opacity-45"
    >
      {loading ? <LoaderCircle size={12} className="animate-spin" /> : <Icon size={12} />}
      {label}
    </button>
  );
}

function getNestedValue(row: JsonRecord, path: string) {
  return path.split(".").reduce<unknown>((value, key) => {
    return value && typeof value === "object"
      ? (value as JsonRecord)[key]
      : undefined;
  }, row);
}

function formatStatus(value: string) {
  const labels: Record<string, string> = {
    PUBLISHED: "已发布",
    NEEDS_REVIEW: "待核验",
    DRAFT: "草稿",
    DISABLED: "已停用",
    SUCCEEDED: "成功",
    FAILED: "失败",
    QUEUED: "排队中",
    RUNNING: "运行中",
    RETRY_WAIT: "等待重试",
    NEEDS_MANUAL_RETRY: "需人工重试",
    ACTIVE: "有效",
    TRUE: "已配置",
    FALSE: "未配置",
  };
  return labels[value] ?? value;
}
