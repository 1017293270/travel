"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import {
  ArrowUpRight,
  Bot,
  Building2,
  CheckCircle2,
  Database,
  MapPinned,
  RefreshCw,
} from "lucide-react";
import AdminShell from "./AdminShell";
import { ErrorState, LoadingState } from "@/components/data/DataState";
import { getApiError } from "@/lib/request";
import { adminApi, queryKeys } from "@/lib/travel-api";

const fallbackCards = [
  { key: "provinces", label: "省级目录", icon: Database },
  { key: "cities", label: "已收录城市", icon: Building2 },
  { key: "places", label: "地点档案", icon: MapPinned },
  { key: "aiRuns", label: "AI 运行记录", icon: Bot },
];

export default function AdminDashboard() {
  const query = useQuery({
    queryKey: queryKeys.admin("dashboard"),
    queryFn: adminApi.dashboard,
    retry: false,
  });

  return (
    <AdminShell
      title="运营总览"
      eyebrow="TODAY · ASIA/SHANGHAI"
      description="查看目录新鲜度、供应商健康与待处理任务。缺少服务端凭据时会明确标记为未配置。"
      actions={
        <button
          type="button"
          onClick={() => void query.refetch()}
          className="inline-flex items-center gap-2 rounded-full border border-line bg-paper px-5 py-2.5 text-[12px] text-ink-soft shadow-sm"
        >
          <RefreshCw
            size={14}
            className={query.isFetching ? "animate-spin" : ""}
          />
          刷新状态
        </button>
      }
    >
      {query.isPending ? (
        <LoadingState label="正在汇总后台运行状态…" />
      ) : query.error ? (
        <ErrorState
          title="后台总览暂时不可用"
          message={getApiError(query.error)}
          onRetry={() => void query.refetch()}
        />
      ) : (
        <>
          <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            {fallbackCards.map(({ key, label, icon: Icon }) => (
              <article
                key={key}
                className="relative overflow-hidden rounded-2xl border border-[#DCE1DA] bg-paper p-5 shadow-sm"
              >
                <div className="flex items-start justify-between">
                  <span className="grid h-9 w-9 place-items-center rounded-xl bg-paper-dim text-dai">
                    <Icon size={16} />
                  </span>
                  <span className="text-[10px] tracking-[0.14em] text-ink-faint">
                    LIVE
                  </span>
                </div>
                <p className="mt-7 text-3xl font-[650] tracking-tight">
                  {query.data?.counts?.[key] ?? "—"}
                </p>
                <p className="mt-1 text-[12px] text-ink-faint">{label}</p>
              </article>
            ))}
          </section>

          <section className="mt-6 grid gap-6 xl:grid-cols-[1.2fr_.8fr]">
            <div className="rounded-2xl border border-[#DCE1DA] bg-paper p-6">
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-[10px] tracking-[0.18em] text-ink-faint">
                    PROVIDER HEALTH
                  </p>
                  <h2 className="mt-2 font-serif text-xl">数据源状态</h2>
                </div>
                <Link
                  href="/admin/settings"
                  className="inline-flex items-center gap-1 text-[11px] text-dai"
                >
                  查看设置
                  <ArrowUpRight size={12} />
                </Link>
              </div>
              <div className="mt-5 divide-y divide-line">
                {(query.data?.providers ?? []).length > 0 ? (
                  query.data?.providers?.map((provider) => (
                    <div
                      key={provider.provider}
                      className="flex items-center gap-4 py-4"
                    >
                      <span
                        className={`h-2 w-2 rounded-full ${
                          !provider.configured
                            ? "bg-ink-faint"
                            : provider.healthy === true
                              ? "bg-ok"
                              : provider.healthy === false
                                ? "bg-seal"
                                : "bg-[#D99B28]"
                        }`}
                      />
                      <div className="min-w-0 flex-1">
                        <p className="text-[13px] font-[600]">
                          {provider.displayName ?? provider.provider}
                        </p>
                        <p className="mt-1 truncate text-[11px] text-ink-faint">
                          {!provider.configured
                            ? "尚未配置服务端凭据"
                            : provider.healthy === null ||
                                provider.healthy === undefined
                              ? "尚未执行健康检查"
                              : provider.lastError ??
                                `最近成功：${formatTime(provider.lastSuccessAt)}`}
                        </p>
                      </div>
                      <span className="text-[11px] text-ink-faint">
                        {typeof provider.successRate === "number"
                          ? `${Math.round(provider.successRate * 100)}%`
                          : "—"}
                      </span>
                    </div>
                  ))
                ) : (
                  <div className="py-10 text-center">
                    <Database
                      size={20}
                      className="mx-auto text-ink-faint"
                    />
                    <p className="mt-3 text-[12px] text-ink-faint">
                      暂无供应商健康记录
                    </p>
                  </div>
                )}
              </div>
            </div>

            <div className="rounded-2xl bg-dai-deep p-6 text-paper">
              <p className="text-[10px] tracking-[0.18em] text-paper/38">
                RELEASE CHECK
              </p>
              <h2 className="mt-2 font-serif text-xl">上线前检查</h2>
              <div className="mt-6 space-y-4">
                {[
                  "全国省市目录已导入",
                  "高德与天气凭据已配置",
                  "MiniMax 生成与校验通过",
                  "PostgreSQL 备份任务正常",
                ].map((label, index) => (
                  <div
                    key={label}
                    className="flex items-center gap-3 text-[12px] text-paper/58"
                  >
                    {index === 0 ? (
                      <CheckCircle2 size={15} className="text-[#7BC48C]" />
                    ) : (
                      <span className="h-[15px] w-[15px] rounded-full border border-paper/20" />
                    )}
                    {label}
                  </div>
                ))}
              </div>
            </div>
          </section>
        </>
      )}
    </AdminShell>
  );
}

function formatTime(value?: string | null) {
  if (!value) return "暂无";
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return value;
  return new Intl.DateTimeFormat("zh-CN", {
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}
