"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AnimatePresence, motion } from "framer-motion";
import {
  AlertTriangle,
  ArrowRight,
  BrainCircuit,
  CalendarDays,
  Check,
  Clock3,
  ExternalLink,
  LoaderCircle,
  MapPin,
  RefreshCw,
  Route,
  Sparkles,
  Wallet,
} from "lucide-react";
import { EmptyState, ErrorState, LoadingState } from "@/components/data/DataState";
import type {
  AiJob,
  Itinerary,
  ItineraryDay,
  ItineraryItem,
} from "@/lib/api-types";
import { getApiError, isServiceUnavailable, requestData } from "@/lib/request";
import {
  aiApi,
  normalizeAiJob,
  queryKeys,
  roomApi,
} from "@/lib/travel-api";

export default function PlanView({
  code,
  initialCityId,
}: {
  code: string;
  initialCityId?: string;
}) {
  const queryClient = useQueryClient();
  const [job, setJob] = useState<AiJob | null>(null);
  const [selectedDay, setSelectedDay] = useState(1);
  const [adjustment, setAdjustment] = useState("");
  const [notice, setNotice] = useState<string | null>(null);

  const itinerariesQuery = useQuery({
    queryKey: queryKeys.itineraries(code),
    queryFn: () => roomApi.itineraries(code),
  });
  const jobQuery = useQuery({
    queryKey: queryKeys.aiJob(job?.id ?? ""),
    queryFn: () => aiApi.job(job!.id),
    enabled: Boolean(job?.id) && !isFinal(job?.status),
    refetchInterval: 2_500,
  });

  useEffect(() => {
    if (jobQuery.data) setJob(jobQuery.data);
  }, [jobQuery.data]);

  useEffect(() => {
    if (!job?.id || isFinal(job.status) || typeof window === "undefined") return;
    const base = process.env.NEXT_PUBLIC_API_BASE_URL ?? "/api/v1";
    const events = new EventSource(`${base}/ai/jobs/${job.id}/events`, {
      withCredentials: true,
    });
    const handleProgress = (event: MessageEvent<string>) => {
      try {
        const parsed = JSON.parse(event.data) as Record<string, unknown>;
        const next = normalizeAiJob(parsed);
        setJob(next);
        if (next.status === "SUCCEEDED") {
          void queryClient.invalidateQueries({
            queryKey: queryKeys.itineraries(code),
          });
          events.close();
        }
        if (next.status === "FAILED" || next.status === "CANCELLED") {
          events.close();
        }
      } catch {
        // 非 JSON 心跳由浏览器忽略，轮询仍是兜底。
      }
    };
    events.onmessage = handleProgress;
    events.addEventListener(
      "progress",
      handleProgress as EventListener,
    );
    events.onerror = () => events.close();
    return () => {
      events.removeEventListener(
        "progress",
        handleProgress as EventListener,
      );
      events.close();
    };
  }, [code, job?.id, job?.status, queryClient]);

  useEffect(() => {
    if (job?.status === "SUCCEEDED") {
      setNotice("MiniMax 已生成一份新草稿，请检查后再采用。");
      void queryClient.invalidateQueries({ queryKey: queryKeys.itineraries(code) });
    }
  }, [code, job?.status, queryClient]);

  const generateMutation = useMutation({
    mutationFn: () => roomApi.generateItinerary(code, initialCityId),
    onSuccess: (createdJob) => {
      setJob(createdJob);
      setNotice(null);
    },
    onError: (error) => {
      setNotice(
        isServiceUnavailable(error)
          ? "MiniMax 尚未配置。请先在管理台设置服务端密钥，系统不会生成假行程。"
          : getApiError(error),
      );
    },
  });
  const activateMutation = useMutation({
    mutationFn: (draftId: string) => roomApi.activateItinerary(code, draftId),
    onSuccess: async () => {
      setNotice("这版行程已成为正式版本，旧版本仍保留在后台。");
      await queryClient.invalidateQueries({ queryKey: queryKeys.itineraries(code) });
    },
    onError: (error) => setNotice(getApiError(error)),
  });
  const adjustmentMutation = useMutation({
    mutationFn: ({
      itineraryId,
      instruction,
    }: {
      itineraryId: string;
      instruction: string;
    }) =>
      requestData<AiJob>({
        method: "POST",
        url: `/rooms/${code}/itineraries/${itineraryId}/adjustments`,
        data: { instruction },
      }),
    onSuccess: (createdJob) => {
      setJob(createdJob);
      setAdjustment("");
      setNotice("调整任务已交给 MiniMax，原行程不会被覆盖。");
    },
    onError: (error) => {
      setNotice(
        isServiceUnavailable(error)
          ? "MiniMax 尚未配置，暂时不能智能调整行程。"
          : getApiError(error),
      );
    },
  });

  if (itinerariesQuery.isPending) {
    return (
      <main className="mx-auto max-w-[1200px] px-5 py-10 md:px-8">
        <LoadingState label="正在读取行程版本…" />
      </main>
    );
  }

  if (itinerariesQuery.error) {
    const unavailable = isServiceUnavailable(itinerariesQuery.error);
    return (
      <main className="mx-auto max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          title={unavailable ? "行程服务尚未就绪" : "暂时无法读取行程"}
          message={getApiError(itinerariesQuery.error)}
          onRetry={() => void itinerariesQuery.refetch()}
        />
      </main>
    );
  }

  const itineraries = itinerariesQuery.data ?? [];
  const active = itineraries.find((item) => item.status === "ACTIVE");
  const draft = itineraries.find((item) => item.status === "AI_DRAFT");
  const current = draft ?? active;
  const day = current?.days.find((item) => item.dayNumber === selectedDay);
  const diff = draft && active ? getDiff(active, draft) : null;
  const generating =
    generateMutation.isPending ||
    adjustmentMutation.isPending ||
    Boolean(job && !isFinal(job.status));

  if (!current) {
    return (
      <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[1000px] px-5 py-16 md:px-8">
        <Link
          href={`/room/${code}/match`}
          className="text-[13px] text-ink-faint hover:text-ink"
        >
          ← 返回匹配结果
        </Link>
        <section className="relative mt-8 overflow-hidden rounded-[28px] bg-dai-deep px-6 py-14 text-paper md:px-14 md:py-20">
          <div className="absolute -right-20 -top-20 h-72 w-72 rounded-full border border-paper/10" />
          <div className="absolute -right-5 top-12 h-40 w-40 rounded-full border border-paper/10" />
          <p className="flex items-center gap-2 text-[12px] tracking-[0.2em] text-paper/45">
            <BrainCircuit size={14} />
            MINIMAX TRIP PLANNER
          </p>
          <h1 className="mt-5 max-w-2xl font-serif text-4xl leading-tight md:text-5xl">
            把共同偏好，
            <br />
            变成能真正出发的每一天。
          </h1>
          <p className="mt-6 max-w-xl text-[14px] leading-8 text-paper/60">
            AI 会读取双方偏好、匹配城市、实时天气、地点事实和路线矩阵。生成结果始终先保存为草稿。
          </p>
          <button
            type="button"
            onClick={() => generateMutation.mutate()}
            disabled={generating}
            className="mt-9 inline-flex items-center gap-2 rounded-full bg-seal px-8 py-3.5 text-[14px] text-paper transition-colors hover:bg-seal-deep disabled:opacity-60"
          >
            {generating ? (
              <LoaderCircle size={16} className="animate-spin" />
            ) : (
              <Sparkles size={16} />
            )}
            {generating ? "正在收集实时信息…" : "用 MiniMax 生成行程草稿"}
          </button>
          <JobProgress job={job} />
        </section>
        {notice && (
          <p className="mt-5 rounded-xl border border-seal/20 bg-seal/[0.04] px-4 py-3 text-[13px] text-seal">
            {notice}
          </p>
        )}
        <div className="mt-10">
          <EmptyState
            title="目前还没有行程版本"
            description="如果 MiniMax 未配置，页面会明确提示，不会用本地示例或模型猜测替代真实结果。"
          />
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-[1300px] px-5 pb-24 md:px-8">
      <header className="flex flex-col gap-6 border-b border-line py-8 md:flex-row md:items-end md:justify-between">
        <div>
          <p className="text-[12px] tracking-[0.2em] text-ink-faint">
            {current.status === "AI_DRAFT" ? "AI DRAFT · 待确认" : "ACTIVE ITINERARY"}
          </p>
          <h1 className="mt-3 font-serif text-3xl tracking-wide md:text-4xl">
            {current.city?.name ?? "共同"} · {current.days.length} 天
          </h1>
          <p className="mt-2 max-w-2xl text-[13px] leading-6 text-ink-faint">
            {current.summary ?? "这份行程已通过地点、时间和预算基础校验。"}
          </p>
        </div>
        <div className="flex flex-wrap gap-3">
          <button
            type="button"
            onClick={() => generateMutation.mutate()}
            disabled={generating}
            className="inline-flex items-center gap-2 rounded-full border border-line px-5 py-2.5 text-[13px] text-ink-soft hover:border-ink-faint disabled:opacity-50"
          >
            {generating ? (
              <LoaderCircle size={14} className="animate-spin" />
            ) : (
              <RefreshCw size={14} />
            )}
            重新生成草稿
          </button>
          {current.status === "AI_DRAFT" && (
            <button
              type="button"
              onClick={() => activateMutation.mutate(current.id)}
              disabled={activateMutation.isPending}
              className="inline-flex items-center gap-2 rounded-full bg-seal px-6 py-2.5 text-[13px] text-paper"
            >
              <Check size={14} />
              采用这版
            </button>
          )}
        </div>
      </header>

      {notice && (
        <p className="mt-5 rounded-xl bg-paper-dim px-4 py-3 text-[12px] text-ink-soft" role="status">
          {notice}
        </p>
      )}
      <JobProgress job={job} />

      {diff && (
        <div className="mt-6 flex flex-wrap gap-2 text-[11px]">
          <span className="rounded-full bg-ok/10 px-3 py-1.5 text-ok">
            新增 {diff.added} 项
          </span>
          <span className="rounded-full bg-seal/10 px-3 py-1.5 text-seal">
            移除 {diff.removed} 项
          </span>
          <span className="rounded-full bg-paper-dim px-3 py-1.5 text-ink-soft">
            与当前正式版对比
          </span>
        </div>
      )}

      <div className="scrollbar-none -mx-5 overflow-x-auto px-5 md:mx-0 md:px-0">
        <div className="flex gap-2 border-b border-line py-5">
          {current.days.map((item) => (
            <button
              key={item.dayNumber}
              type="button"
              onClick={() => setSelectedDay(item.dayNumber)}
              className={`relative shrink-0 rounded-full px-4 py-2 text-[13px] ${
                selectedDay === item.dayNumber
                  ? "text-paper"
                  : "text-ink-soft hover:text-ink"
              }`}
            >
              {selectedDay === item.dayNumber && (
                <motion.span
                  layoutId="itinerary-day-tab"
                  className="absolute inset-0 rounded-full bg-dai"
                />
              )}
              <span className="relative">
                第 {item.dayNumber} 天
                {item.date ? ` · ${formatDate(item.date)}` : ""}
              </span>
            </button>
          ))}
        </div>
      </div>

      <div className="mt-8 grid gap-8 lg:grid-cols-[minmax(0,1fr)_320px]">
        <section className="min-w-0">
          <AnimatePresence mode="wait">
            {day ? (
              <motion.div
                key={day.dayNumber}
                initial={{ opacity: 0, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -8 }}
              >
                <div className="flex items-end justify-between border-b border-line pb-5">
                  <div>
                    <p className="text-[12px] text-ink-faint">DAY {day.dayNumber}</p>
                    <h2 className="mt-2 font-serif text-2xl">
                      {day.theme ?? "今天慢慢走"}
                    </h2>
                  </div>
                  {typeof day.estimatedCost === "number" && (
                    <span className="text-[12px] text-ink-faint">
                      预计 ¥{day.estimatedCost}/人
                    </span>
                  )}
                </div>
                <div className="mt-6 space-y-3">
                  {day.items.map((item, index) => (
                    <ItineraryCard
                      key={item.id}
                      item={item}
                      index={index}
                    />
                  ))}
                  {day.items.length === 0 && (
                    <EmptyState
                      title="这一天还没有安排"
                      description="可以在右侧告诉 MiniMax 你希望怎么调整。"
                    />
                  )}
                </div>
                {day.rainyDayAlternative && (
                  <div className="mt-6 flex gap-3 rounded-2xl border border-line bg-paper-dim/50 p-5">
                    <AlertTriangle size={17} className="mt-0.5 shrink-0 text-seal" />
                    <div>
                      <p className="text-[13px] font-[630]">雨天替代</p>
                      <p className="mt-1 text-[12px] leading-6 text-ink-soft">
                        {day.rainyDayAlternative}
                      </p>
                    </div>
                  </div>
                )}
              </motion.div>
            ) : (
              <EmptyState
                title="没有找到这一天"
                description="请选择已有日期，或重新生成一份行程草稿。"
              />
            )}
          </AnimatePresence>
        </section>

        <aside className="self-start rounded-2xl bg-dai-deep p-6 text-paper lg:sticky lg:top-24">
          <p className="flex items-center gap-2 text-[11px] tracking-[0.18em] text-paper/45">
            <BrainCircuit size={13} />
            MINIMAX ADJUSTMENT
          </p>
          <h2 className="mt-4 font-serif text-xl">告诉 AI 哪里要变</h2>
          <p className="mt-2 text-[12px] leading-6 text-paper/50">
            例如“第二天不要早起，博物馆换到雨天”。调整会另存为新草稿。
          </p>
          <textarea
            value={adjustment}
            onChange={(event) => setAdjustment(event.target.value)}
            rows={5}
            placeholder="写下你的调整要求…"
            className="mt-5 w-full resize-none rounded-xl border border-paper/15 bg-paper/[0.06] px-4 py-3 text-[13px] text-paper outline-none placeholder:text-paper/30 focus:border-paper/35"
          />
          <button
            type="button"
            onClick={() =>
              adjustmentMutation.mutate({
                itineraryId: current.id,
                instruction: adjustment.trim(),
              })
            }
            disabled={!adjustment.trim() || generating}
            className="mt-3 inline-flex w-full items-center justify-center gap-2 rounded-full bg-seal px-5 py-3 text-[13px] text-paper disabled:opacity-40"
          >
            {generating ? (
              <LoaderCircle size={14} className="animate-spin" />
            ) : (
              <Sparkles size={14} />
            )}
            生成调整草稿
          </button>
          {(current.assumptions?.length || current.risks?.length) && (
            <div className="mt-6 border-t border-paper/10 pt-5 text-[11px] leading-6 text-paper/45">
              {[...(current.assumptions ?? []), ...(current.risks ?? [])]
                .slice(0, 4)
                .map((text) => (
                  <p key={text}>· {text}</p>
                ))}
            </div>
          )}
        </aside>
      </div>
    </main>
  );
}

function JobProgress({ job }: { job: AiJob | null }) {
  if (!job || isFinal(job.status)) {
    if (job?.status === "FAILED") {
      return (
        <p className="mt-5 flex items-center gap-2 text-[12px] text-seal">
          <AlertTriangle size={14} />
          {job.error ?? "生成失败，原行程未受影响。"}
        </p>
      );
    }
    return null;
  }
  const progress = Math.max(4, Math.min(100, job.progress ?? 8));
  return (
    <div className="mt-6 max-w-xl" aria-live="polite">
      <div className="flex items-center justify-between text-[11px] text-ink-faint">
        <span>{job.message ?? "MiniMax 正在整理路线与事实…"}</span>
        <span>{progress}%</span>
      </div>
      <div className="mt-2 h-1 overflow-hidden rounded-full bg-paper-dim">
        <motion.div
          animate={{ width: `${progress}%` }}
          className="h-full rounded-full bg-seal"
        />
      </div>
    </div>
  );
}

function ItineraryCard({
  item,
  index,
}: {
  item: ItineraryItem;
  index: number;
}) {
  const place = item.place;
  return (
    <article className="grid gap-4 rounded-2xl border border-line bg-paper p-5 shadow-card sm:grid-cols-[72px_1fr]">
      <div>
        <p className="text-[12px] font-[630] text-dai">
          {item.startTime ?? `第 ${index + 1} 站`}
        </p>
        {item.endTime && (
          <p className="mt-1 text-[11px] text-ink-faint">至 {item.endTime}</p>
        )}
      </div>
      <div className="min-w-0">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h3 className="font-serif text-lg">
              {place?.name ?? `地点 ${item.placeId}`}
            </h3>
            {place?.address && (
              <p className="mt-1 flex items-center gap-1 text-[11px] text-ink-faint">
                <MapPin size={11} />
                {place.address}
              </p>
            )}
          </div>
          {typeof item.estimatedCost === "number" && (
            <span className="flex items-center gap-1 text-[11px] text-ink-faint">
              <Wallet size={12} />
              ¥{item.estimatedCost}
            </span>
          )}
        </div>
        {item.reason && (
          <p className="mt-3 text-[12px] leading-6 text-ink-soft">{item.reason}</p>
        )}
        {(item.travelMinutes || item.transportMode) && (
          <p className="mt-3 flex items-center gap-1.5 text-[11px] text-ink-faint">
            <Route size={12} />
            {item.transportMode ?? "交通方式待确认"}
            {item.travelMinutes ? ` · 约 ${item.travelMinutes} 分钟` : ""}
          </p>
        )}
        {item.risks?.map((risk) => (
          <p key={risk} className="mt-2 text-[11px] text-seal">
            注意 · {risk}
          </p>
        ))}
        {item.citations && item.citations.length > 0 && (
          <div className="mt-3 flex flex-wrap gap-2">
            {item.citations.map((citation) => (
              <a
                key={citation.url}
                href={citation.url}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 text-[10px] text-dai underline-offset-4 hover:underline"
              >
                {citation.title ?? "事实来源"}
                <ExternalLink size={10} />
              </a>
            ))}
          </div>
        )}
      </div>
    </article>
  );
}

function isFinal(status?: AiJob["status"]) {
  return status === "SUCCEEDED" || status === "FAILED" || status === "CANCELLED";
}

function getDiff(active: Itinerary, draft: Itinerary) {
  const activeIds = new Set(
    active.days.flatMap((day: ItineraryDay) =>
      day.items.map((item) => item.placeId),
    ),
  );
  const draftIds = new Set(
    draft.days.flatMap((day: ItineraryDay) =>
      day.items.map((item) => item.placeId),
    ),
  );
  return {
    added: Array.from(draftIds).filter((id) => !activeIds.has(id)).length,
    removed: Array.from(activeIds).filter((id) => !draftIds.has(id)).length,
  };
}

function formatDate(value: string) {
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return value;
  return new Intl.DateTimeFormat("zh-CN", {
    month: "numeric",
    day: "numeric",
    weekday: "short",
  }).format(date);
}
