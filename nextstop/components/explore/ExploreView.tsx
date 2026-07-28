"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AnimatePresence, motion } from "framer-motion";
import {
  ArrowRight,
  Check,
  ChevronRight,
  LoaderCircle,
  LockKeyhole,
  MapPin,
  RotateCcw,
  Search,
} from "lucide-react";
import ChinaMap from "@/components/ChinaMap";
import { EmptyState, ErrorState, LoadingState } from "@/components/data/DataState";
import SourceMetaLine from "@/components/data/SourceMetaLine";
import { useRoom } from "@/hooks/useRoom";
import type { City, VoteValue } from "@/lib/api-types";
import { getApiError } from "@/lib/request";
import { catalogApi, queryKeys, roomApi } from "@/lib/travel-api";

const VOTE_OPTIONS: Array<{
  value: VoteValue;
  label: string;
  active: string;
}> = [
  { value: "WANT", label: "很想去", active: "border-seal bg-seal text-paper" },
  { value: "MAYBE", label: "可以考虑", active: "border-ok bg-ok text-paper" },
  { value: "NO", label: "明确不去", active: "border-ink-faint bg-ink-faint text-paper" },
];

export default function ExploreView({ code }: { code: string }) {
  const queryClient = useQueryClient();
  const { room, loading: roomLoading, error: roomError, refresh } = useRoom(code);
  const [focusId, setFocusId] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [notice, setNotice] = useState<string | null>(null);
  const [localVotes, setLocalVotes] = useState<Record<string, VoteValue>>({});

  const provincesQuery = useQuery({
    queryKey: queryKeys.provinces,
    queryFn: catalogApi.provinces,
    staleTime: 24 * 60 * 60_000,
  });

  const citiesQuery = useQuery({
    queryKey: queryKeys.cities(
      query ? undefined : focusId ?? undefined,
      query || undefined,
    ),
    queryFn: () =>
      catalogApi.cities(
        query ? undefined : focusId ?? undefined,
        query || undefined,
      ),
    enabled: Boolean(focusId) || Boolean(query),
  });

  const votesQuery = useQuery({
    queryKey: queryKeys.votes(code),
    queryFn: () => roomApi.voteState(code),
    enabled: Boolean(room?.currentMemberId),
  });

  useEffect(() => {
    const serverVotes = votesQuery.data?.votes;
    if (!serverVotes) return;
    setLocalVotes(
      Object.fromEntries(serverVotes.map((vote) => [vote.cityId, vote.value])),
    );
  }, [votesQuery.data?.votes]);

  const voteMutation = useMutation({
    mutationFn: ({
      cityId,
      value,
    }: {
      cityId: string;
      value: VoteValue | null;
    }) =>
      value
        ? roomApi.vote(code, cityId, value)
        : roomApi.removeVote(code, cityId),
    onMutate: ({ cityId, value }) => {
      const previous = localVotes[cityId];
      setLocalVotes((current) => {
        const next = { ...current };
        if (value) next[cityId] = value;
        else delete next[cityId];
        return next;
      });
      return { previous, cityId };
    },
    onError: (error, _variables, context) => {
      if (context) {
        setLocalVotes((current) => {
          const next = { ...current };
          if (context.previous) next[context.cityId] = context.previous;
          else delete next[context.cityId];
          return next;
        });
      }
      setNotice(getApiError(error));
    },
    onSuccess: async (state) => {
      queryClient.setQueryData(queryKeys.votes(code), state);
      await queryClient.invalidateQueries({ queryKey: queryKeys.votes(code) });
    },
  });

  const submitMutation = useMutation({
    mutationFn: () => roomApi.submitVotes(code),
    onSuccess: async (result) => {
      setNotice(
        result.revealed
          ? "两个人都提交了，匹配结果已经揭晓。"
          : "你的选择已封存，等朋友提交后一起揭晓。",
      );
      await queryClient.invalidateQueries({ queryKey: queryKeys.room(code) });
      await queryClient.invalidateQueries({ queryKey: queryKeys.votes(code) });
      await queryClient.invalidateQueries({ queryKey: queryKeys.match(code) });
    },
    onError: (error) => setNotice(getApiError(error)),
  });

  const withdrawMutation = useMutation({
    mutationFn: () => roomApi.withdrawVotes(code),
    onSuccess: async () => {
      setNotice("已撤回提交，可以继续修改。");
      await queryClient.invalidateQueries({ queryKey: queryKeys.votes(code) });
      await queryClient.invalidateQueries({ queryKey: queryKeys.match(code) });
    },
    onError: (error) => setNotice(getApiError(error)),
  });

  const positiveCount = Object.values(localVotes).filter(
    (value) => value === "WANT" || value === "MAYBE",
  ).length;
  const submitted =
    votesQuery.data?.submitted ??
    room?.voteState?.submitted ??
    room?.voteSubmitted ??
    false;
  const revealed =
    votesQuery.data?.revealed ??
    room?.voteState?.revealed ??
    room?.revealed ??
    false;
  const cities = citiesQuery.data ?? [];
  const provinces = provincesQuery.data ?? [];
  const currentProvince = provinces.find((province) => province.id === focusId);

  if (roomLoading || provincesQuery.isPending) {
    return (
      <main className="mx-auto max-w-[1520px] px-5 py-10 md:px-8">
        <LoadingState />
      </main>
    );
  }

  if (roomError || !room) {
    return (
      <main className="mx-auto max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          message={roomError ?? "没有找到这个旅行房间。"}
          onRetry={() => void refresh()}
        />
      </main>
    );
  }

  if (provincesQuery.error) {
    return (
      <main className="mx-auto max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          title="城市目录暂时不可用"
          message={getApiError(provincesQuery.error)}
          onRetry={() => void provincesQuery.refetch()}
        />
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-[1520px] px-5 pb-36 md:px-8">
      <header className="flex flex-col gap-6 border-b border-line py-8 md:flex-row md:items-end md:justify-between">
        <div>
          <p className="flex items-center gap-2 text-[13px] tracking-[0.16em] text-ink-faint">
            <LockKeyhole size={14} />
            双方提交前，选择彼此不可见
          </p>
          <h1 className="mt-3 font-serif text-[34px] leading-[1.15] tracking-wide md:text-[40px]">
            目的地探索
          </h1>
          <p className="mt-2 text-[14px] text-ink-faint">
            从全国目录里选择 3-10 座正向候选 · 已选择 {positiveCount} 座
          </p>
        </div>
        <label className="flex w-full items-center gap-2 rounded-full border border-line bg-paper px-4 py-3 md:w-80">
          <Search size={16} className="text-ink-faint" />
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="搜索城市"
            className="min-w-0 flex-1 bg-transparent text-[14px] outline-none placeholder:text-ink-faint"
          />
        </label>
      </header>

      <div className="grid min-w-0 gap-8 py-8 min-[1080px]:grid-cols-[minmax(0,1.1fr)_minmax(400px,.9fr)] xl:grid-cols-[minmax(0,1.22fr)_minmax(430px,.78fr)] xl:gap-10">
        <section className="min-w-0 min-[1080px]:sticky min-[1080px]:top-24 min-[1080px]:self-start">
          <ChinaMap
            roomCode={code}
            provinces={provinces}
            cities={cities}
            focusId={focusId}
            onFocusChange={(id) => {
              setFocusId(id);
              setQuery("");
            }}
            onUnsupported={(name) =>
              setNotice(`${name}已在全国目录中，但还没有完成首轮数据同步。`)
            }
          />
          <div className="scrollbar-none mt-4 flex gap-2 overflow-x-auto pb-2">
            {provinces.map((province) => (
              <button
                key={province.id}
                type="button"
                onClick={() => {
                  setFocusId(province.id);
                  setQuery("");
                }}
                className={`shrink-0 rounded-full border px-4 py-2.5 text-[13px] transition-colors ${
                  focusId === province.id
                    ? "border-dai bg-dai text-paper"
                    : "border-line bg-paper text-ink-soft hover:border-ink-faint"
                }`}
              >
                {province.name}
                {typeof province.cityCount === "number" && ` · ${province.cityCount}`}
              </button>
            ))}
          </div>
        </section>

        <section className="min-w-0">
          <div className="flex items-end justify-between gap-4">
            <div>
              <p className="text-[13px] tracking-[0.16em] text-ink-faint">
                {query ? "搜索结果" : currentProvince?.shortName ?? "城市目录"}
              </p>
              <h2 className="mt-2 font-serif text-[26px] leading-9">
                {query
                  ? `“${query}”`
                  : currentProvince
                    ? `${currentProvince.name}的城市`
                    : "请选择省份"}
              </h2>
            </div>
            <span className="text-[13px] text-ink-faint">
              {focusId || query ? `${cities.length} 座` : "等待选择"}
            </span>
          </div>
          {currentProvince && (
            <div className="mt-3">
              <SourceMetaLine meta={currentProvince} compact />
            </div>
          )}

          {!focusId && !query ? (
            <div className="mt-6 flex min-h-56 flex-col items-center justify-center rounded-2xl border border-dashed border-line bg-paper-dim/45 px-6 text-center">
              <span className="flex h-11 w-11 items-center justify-center rounded-full border border-line bg-paper text-dai">
                <MapPin size={18} />
              </span>
              <p className="mt-4 font-serif text-xl">先从地图选择一个省份</p>
              <p className="mt-2 max-w-md text-[13px] leading-6 text-ink-faint">
                地图会自动靠近，并在这里列出城市。红点用于查看详情，真正加入候选需要在城市卡片上标记偏好。
              </p>
            </div>
          ) : citiesQuery.isFetching && !cities.length ? (
            <LoadingState label="正在读取城市目录…" />
          ) : citiesQuery.error ? (
            <div className="mt-6">
              <ErrorState
                message={getApiError(citiesQuery.error)}
                onRetry={() => void citiesQuery.refetch()}
              />
            </div>
          ) : cities.length === 0 ? (
            <div className="mt-6">
              <EmptyState
                title="暂时没有可展示的城市"
                description="这通常表示 Java 后台还未导入省市目录，或当前筛选没有结果。"
              />
            </div>
          ) : (
            <motion.div layout className="mt-6 space-y-3">
              <AnimatePresence initial={false}>
                {cities.map((city) => (
                  <CityVoteCard
                    key={city.id}
                    city={city}
                    code={code}
                    value={localVotes[city.id] ?? city.myVote ?? null}
                    disabled={submitted || voteMutation.isPending}
                    onChange={(value) =>
                      voteMutation.mutate({ cityId: city.id, value })
                    }
                  />
                ))}
              </AnimatePresence>
            </motion.div>
          )}
        </section>
      </div>

      <div className="fixed inset-x-0 bottom-0 z-40 border-t border-line bg-paper/95 backdrop-blur-xl">
        <div className="mx-auto flex max-w-[1520px] flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center sm:justify-between md:px-8">
          <div>
            <p className="text-[14px] text-ink-soft">
              {submitted
                ? revealed
                  ? "共同选择已经揭晓"
                  : "你的选择已封存，正在等朋友"
                : `还可选择 ${Math.max(0, 10 - positiveCount)} 座正向候选`}
            </p>
            {notice && (
              <p className="mt-1 text-[12px] text-seal" role="status">
                {notice}
              </p>
            )}
          </div>
          <div className="flex items-center gap-3">
            {submitted && !revealed && (
              <button
                type="button"
                onClick={() => withdrawMutation.mutate()}
                disabled={withdrawMutation.isPending}
                className="inline-flex items-center gap-2 rounded-full border border-line px-5 py-2.5 text-[13px] text-ink-soft"
              >
                <RotateCcw size={14} />
                撤回
              </button>
            )}
            {submitted ? (
              <Link
                href={`/room/${code}/match`}
                className="inline-flex items-center gap-2 rounded-full bg-seal px-7 py-3 text-[14px] text-paper"
              >
                查看匹配状态
                <ArrowRight size={15} />
              </Link>
            ) : (
              <button
                type="button"
                onClick={() => submitMutation.mutate()}
                disabled={
                  positiveCount < 3 ||
                  positiveCount > 10 ||
                  submitMutation.isPending
                }
                className="inline-flex items-center gap-2 rounded-full bg-seal px-7 py-3 text-[14px] text-paper transition-colors hover:bg-seal-deep disabled:cursor-not-allowed disabled:bg-ink-faint/50"
              >
                {submitMutation.isPending ? (
                  <LoaderCircle size={15} className="animate-spin" />
                ) : (
                  <Check size={15} />
                )}
                封存我的选择
              </button>
            )}
          </div>
        </div>
      </div>
    </main>
  );
}

function CityVoteCard({
  city,
  code,
  value,
  disabled,
  onChange,
}: {
  city: City;
  code: string;
  value: VoteValue | null;
  disabled: boolean;
  onChange: (value: VoteValue | null) => void;
}) {
  const tags = city.tags ?? [];
  return (
    <motion.article
      layout
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0 }}
      className="rounded-2xl border border-line bg-paper p-5 shadow-card"
    >
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <Link
            href={`/room/${code}/city/${city.id}`}
            className="group inline-flex items-center gap-2"
          >
            <h3 className="font-serif text-[22px]">{city.name}</h3>
            <ChevronRight
              size={15}
              className="text-ink-faint transition-transform group-hover:translate-x-0.5"
            />
          </Link>
          <p className="mt-1 line-clamp-2 text-[14px] leading-6 text-ink-soft">
            {city.tagline ?? city.summary ?? "详细内容将在首次访问时按需同步。"}
          </p>
        </div>
        {city.placeCount !== undefined && (
          <span className="shrink-0 text-[12px] text-ink-faint">
            {city.placeCount} 个地点
          </span>
        )}
      </div>
      <div className="mt-4 flex flex-wrap gap-2">
        {tags.slice(0, 4).map((tag) => (
          <span
            key={tag}
            className="rounded-full bg-paper-dim px-2.5 py-1 text-[12px] text-ink-soft"
          >
            {tag}
          </span>
        ))}
        {city.bestSeason && (
          <span className="inline-flex items-center gap-1 rounded-full bg-paper-dim px-2.5 py-1 text-[12px] text-ink-soft">
            <MapPin size={11} />
            {city.bestSeason}
          </span>
        )}
      </div>
      <div className="mt-5 flex flex-wrap gap-2">
        {VOTE_OPTIONS.map((option) => (
          <button
            key={option.value}
            type="button"
            disabled={disabled}
            aria-pressed={value === option.value}
            onClick={() => onChange(value === option.value ? null : option.value)}
            className={`rounded-full border px-3.5 py-1.5 text-[13px] transition-colors disabled:cursor-not-allowed disabled:opacity-60 ${
              value === option.value
                ? option.active
                : "border-line text-ink-soft hover:border-ink-faint"
            }`}
          >
            {option.label}
          </button>
        ))}
      </div>
      <div className="mt-4 border-t border-line pt-3">
        <SourceMetaLine meta={city} compact />
      </div>
    </motion.article>
  );
}
