"use client";

import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Bot,
  CheckCircle2,
  CloudSun,
  Database,
  ExternalLink,
  Globe2,
  LoaderCircle,
  MapPinned,
  Plus,
  RefreshCw,
  ShieldAlert,
} from "lucide-react";
import AdminShell from "./AdminShell";
import { ErrorState, LoadingState } from "@/components/data/DataState";
import { getApiError } from "@/lib/request";
import { adminApi, queryKeys } from "@/lib/travel-api";

const providerMeta = {
  AMAP: {
    icon: MapPinned,
    title: "高德开放平台",
    description: "城市 POI、照片、营业信息与路线矩阵",
  },
  QWEATHER: {
    icon: CloudSun,
    title: "和风天气",
    description: "实时天气、逐日预报与预警",
  },
  MINIMAX: {
    icon: Bot,
    title: "MiniMax",
    description: "匹配解释、行程生成与调整",
  },
};

export default function AdminSettings() {
  const queryClient = useQueryClient();
  const [domain, setDomain] = useState("");
  const [notice, setNotice] = useState<string | null>(null);
  const [catalogNotice, setCatalogNotice] = useState<string | null>(null);
  const providersQuery = useQuery({
    queryKey: queryKeys.admin("providers"),
    queryFn: adminApi.providers,
    retry: false,
  });
  const domainsQuery = useQuery({
    queryKey: queryKeys.admin("settings"),
    queryFn: adminApi.settings,
    retry: false,
  });
  const addDomain = useMutation({
    mutationFn: (value: string) => adminApi.addTrustedDomain(value),
    onSuccess: async () => {
      setDomain("");
      setNotice("可信域名已保存，后续联网核验会优先使用该域名。");
      await queryClient.invalidateQueries({
        queryKey: queryKeys.admin("settings"),
      });
    },
    onError: (error) => setNotice(getApiError(error)),
  });
  const refreshCatalog = useMutation({
    mutationFn: adminApi.refreshNationalCatalog,
    onSuccess: async () => {
      setCatalogNotice("全国省市目录同步已加入队列，可在“同步任务”查看进度。");
      await queryClient.invalidateQueries({
        queryKey: queryKeys.admin("jobs"),
      });
    },
    onError: (error) => setCatalogNotice(getApiError(error)),
  });

  const submitDomain = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const normalized = domain
      .trim()
      .replace(/^https?:\/\//i, "")
      .replace(/\/.*$/, "")
      .toLowerCase();
    if (normalized) addDomain.mutate(normalized);
  };

  return (
    <AdminShell
      title="数据源与系统设置"
      description="密钥只从服务端 Secret 读取。这个页面只显示配置状态，不展示或回传任何凭据。"
    >
      {providersQuery.isPending ? (
        <LoadingState label="正在检查供应商配置…" />
      ) : providersQuery.error ? (
        <ErrorState
          title="暂时无法读取配置状态"
          message={getApiError(providersQuery.error)}
          onRetry={() => void providersQuery.refetch()}
        />
      ) : (
        <div className="grid gap-5 xl:grid-cols-3">
          {providersQuery.data?.map((provider) => {
            const meta =
              providerMeta[
                provider.provider.toUpperCase() as keyof typeof providerMeta
              ];
            const Icon = meta?.icon ?? Database;
            return (
              <article
                key={provider.provider}
                className="rounded-2xl border border-[#DCE1DA] bg-paper p-6 shadow-sm"
              >
                <div className="flex items-start justify-between">
                  <span className="grid h-11 w-11 place-items-center rounded-2xl bg-paper-dim text-dai">
                    <Icon size={19} />
                  </span>
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[10px] ${
                      provider.configured
                        ? "bg-ok/10 text-ok"
                        : "bg-seal/10 text-seal"
                    }`}
                  >
                    {provider.configured ? (
                      <CheckCircle2 size={11} />
                    ) : (
                      <ShieldAlert size={11} />
                    )}
                    {provider.configured ? "已配置" : "未配置"}
                  </span>
                </div>
                <h2 className="mt-6 font-serif text-xl">
                  {meta?.title ?? provider.displayName ?? provider.provider}
                </h2>
                <p className="mt-2 min-h-12 text-[12px] leading-6 text-ink-faint">
                  {meta?.description ?? "外部旅行数据供应商"}
                </p>
                <div className="mt-5 space-y-2 border-t border-line pt-4 text-[11px] text-ink-faint">
                  <p>
                    健康状态：
                    {provider.configured
                      ? provider.healthy === true
                        ? "正常"
                        : provider.healthy === false
                          ? "异常"
                          : "未检测"
                      : "等待配置"}
                  </p>
                  <p>最近成功：{formatTime(provider.lastSuccessAt)}</p>
                  <p className="line-clamp-2">
                    最近错误：{provider.lastError ?? "暂无"}
                  </p>
                </div>
                {provider.provider.toUpperCase() === "AMAP" && (
                  <button
                    type="button"
                    disabled={!provider.configured || refreshCatalog.isPending}
                    onClick={() => refreshCatalog.mutate()}
                    className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-full border border-line px-4 py-2.5 text-[11px] text-ink-soft transition-colors hover:border-ink-faint hover:text-ink disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    <RefreshCw
                      size={13}
                      className={refreshCatalog.isPending ? "animate-spin" : ""}
                    />
                    {refreshCatalog.isPending ? "正在提交…" : "同步全国省市目录"}
                  </button>
                )}
              </article>
            );
          })}
          {providersQuery.data?.length === 0 && (
            <div className="col-span-full rounded-2xl border border-dashed border-[#DCE1DA] bg-paper p-10 text-center">
              <Database size={21} className="mx-auto text-ink-faint" />
              <p className="mt-3 text-[13px] text-ink-faint">
                后台尚未返回供应商配置记录
              </p>
            </div>
          )}
        </div>
      )}
      {catalogNotice && (
        <p
          className="mt-4 rounded-xl border border-line bg-paper px-4 py-3 text-[12px] text-ink-soft"
          role="status"
        >
          {catalogNotice}
        </p>
      )}

      <section className="mt-6 rounded-2xl border border-[#DCE1DA] bg-paper p-6 shadow-sm md:p-8">
        <div className="flex flex-col gap-5 md:flex-row md:items-end md:justify-between">
          <div>
            <p className="text-[10px] tracking-[0.2em] text-ink-faint">
              TRUSTED SOURCES
            </p>
            <h2 className="mt-2 font-serif text-xl">官网与文旅可信域名</h2>
            <p className="mt-2 text-[12px] leading-6 text-ink-faint">
              MiniMax 联网核验会优先限制在这里配置的景区官网、政府和文旅域名。
            </p>
          </div>
          <form
            onSubmit={submitDomain}
            className="flex w-full gap-2 md:w-auto"
          >
            <label className="flex min-w-0 flex-1 items-center gap-2 rounded-full border border-line px-4 py-2.5 md:w-72">
              <Globe2 size={14} className="shrink-0 text-ink-faint" />
              <input
                value={domain}
                onChange={(event) => setDomain(event.target.value)}
                placeholder="例如：whlyj.beijing.gov.cn"
                className="min-w-0 flex-1 bg-transparent text-[12px] outline-none placeholder:text-ink-faint"
                required
              />
            </label>
            <button
              type="submit"
              disabled={!domain.trim() || addDomain.isPending}
              className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-dai text-paper disabled:opacity-45"
              aria-label="添加可信域名"
            >
              {addDomain.isPending ? (
                <LoaderCircle size={14} className="animate-spin" />
              ) : (
                <Plus size={15} />
              )}
            </button>
          </form>
        </div>
        {notice && (
          <p className="mt-4 rounded-xl bg-paper-dim px-4 py-3 text-[12px] text-ink-soft">
            {notice}
          </p>
        )}
        {domainsQuery.isPending ? (
          <div className="mt-6 h-16 animate-pulse rounded-xl bg-paper-dim" />
        ) : domainsQuery.error ? (
          <p className="mt-6 text-[12px] text-seal">
            {getApiError(domainsQuery.error)}
          </p>
        ) : (
          <div className="mt-6 flex flex-wrap gap-2">
            {domainsQuery.data?.map((item) => (
              <span
                key={item.id}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-2 text-[11px] ${
                  item.enabled
                    ? "border-line text-ink-soft"
                    : "border-line bg-paper-dim text-ink-faint line-through"
                }`}
              >
                <span
                  className={`h-1.5 w-1.5 rounded-full ${
                    item.enabled ? "bg-ok" : "bg-ink-faint"
                  }`}
                />
                {item.domain}
              </span>
            ))}
            {domainsQuery.data?.length === 0 && (
              <p className="text-[12px] text-ink-faint">
                尚未配置可信域名；扩大搜索得到的内容会标记为待核验。
              </p>
            )}
          </div>
        )}
      </section>

      <section className="mt-6 rounded-2xl bg-dai-deep p-6 text-paper md:p-8">
        <p className="text-[10px] tracking-[0.2em] text-paper/38">
          SECURITY BOUNDARY
        </p>
        <h2 className="mt-2 font-serif text-xl">凭据配置方式</h2>
        <p className="mt-3 max-w-3xl text-[12px] leading-7 text-paper/52">
          通过部署环境变量或 Secret Manager 配置 AMAP_API_KEY、QWEATHER_API_KEY 和
          MINIMAX_API_KEY，然后重启 API 容器。页面不会提供粘贴密钥的输入框，避免密钥进入浏览器、日志或数据库。
        </p>
        <a
          href="https://platform.minimaxi.com/docs/api-reference/api-overview"
          target="_blank"
          rel="noreferrer"
          className="mt-5 inline-flex items-center gap-1.5 text-[11px] text-paper/65 underline-offset-4 hover:underline"
        >
          MiniMax API 文档
          <ExternalLink size={11} />
        </a>
      </section>
    </AdminShell>
  );
}

function formatTime(value?: string | null) {
  if (!value) return "暂无";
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
