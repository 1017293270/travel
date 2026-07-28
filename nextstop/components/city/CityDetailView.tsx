"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  ArrowLeft,
  ChevronDown,
  CloudSun,
  Clock3,
  ExternalLink,
  LoaderCircle,
  MapPin,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  Star,
  Ticket,
} from "lucide-react";
import { EmptyState, ErrorState, LoadingState } from "@/components/data/DataState";
import SourceMetaLine from "@/components/data/SourceMetaLine";
import PlaceSyncState from "@/components/city/PlaceSyncState";
import type { Place, PlaceCategory } from "@/lib/api-types";
import { getApiError, isServiceUnavailable } from "@/lib/request";
import { catalogApi, queryKeys } from "@/lib/travel-api";

const CATEGORIES: Array<{ value: string; label: string }> = [
  { value: "", label: "全部" },
  { value: "ATTRACTION", label: "景点" },
  { value: "FOOD", label: "美食" },
  { value: "EXPERIENCE", label: "体验" },
];

export default function CityDetailView({
  code,
  cityId,
}: {
  code: string;
  cityId: string;
}) {
  const queryClient = useQueryClient();
  const [category, setCategory] = useState("");
  const [notice, setNotice] = useState<string | null>(null);
  const cityQuery = useQuery({
    queryKey: queryKeys.city(cityId),
    queryFn: () => catalogApi.city(cityId),
  });
  const placesQuery = useQuery({
    queryKey: queryKeys.places(cityId, category || undefined),
    queryFn: () => catalogApi.places(cityId, category || undefined),
    refetchInterval: (query) =>
      query.state.data?.refreshStatus === "UPDATING" ? 5_000 : false,
  });
  const weatherQuery = useQuery({
    queryKey: queryKeys.weather(cityId),
    queryFn: () => catalogApi.weather(cityId),
    retry: false,
    staleTime: 15 * 60_000,
  });
  const refreshMutation = useMutation({
    mutationFn: catalogApi.refreshPlace,
    onSuccess: async (_result, placeId) => {
      const placeName =
        placesQuery.data?.items.find((place) => place.id === placeId)?.name ??
        "该地点";
      setNotice(`“${placeName}”已加入重新核验队列，旧数据会继续展示。`);
      await queryClient.invalidateQueries({ queryKey: ["catalog", "places", cityId] });
      await queryClient.invalidateQueries({ queryKey: queryKeys.place(placeId) });
    },
    onError: (error) => setNotice(getApiError(error)),
  });

  if (cityQuery.isPending) {
    return (
      <main className="mx-auto max-w-[1200px] px-5 py-10 md:px-8">
        <LoadingState label="正在读取城市档案…" />
      </main>
    );
  }

  if (cityQuery.error || !cityQuery.data) {
    return (
      <main className="mx-auto max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          message={getApiError(cityQuery.error)}
          onRetry={() => void cityQuery.refetch()}
        />
      </main>
    );
  }

  const city = cityQuery.data;
  const places = placesQuery.data?.items ?? [];
  const refreshStatus = placesQuery.data?.refreshStatus;

  return (
    <main className="mx-auto max-w-[1200px] px-5 pb-24 md:px-8">
      <header className="relative overflow-hidden border-b border-line py-10 md:py-16">
        <div
          className="pointer-events-none absolute -right-12 -top-20 select-none font-serif text-[220px] leading-none text-dai/[0.045]"
          aria-hidden
        >
          {city.name.charAt(0)}
        </div>
        <Link
          href={`/room/${code}/explore`}
          className="inline-flex items-center gap-1.5 text-[13px] text-ink-faint hover:text-ink"
        >
          <ArrowLeft size={15} />
          返回目的地探索
        </Link>
        <p className="mt-8 text-[11px] tracking-[0.24em] text-ink-faint">
          {city.pinyin?.toUpperCase() ?? city.adcode ?? "CITY GUIDE"}
        </p>
        <h1 className="mt-3 font-serif text-5xl tracking-wide md:text-7xl">
          {city.name}
        </h1>
        <p className="mt-5 max-w-2xl text-[15px] leading-8 text-ink-soft">
          {city.summary ??
            city.tagline ??
            "城市基础档案已收录，景点与美食将在访问时从实时数据源按需更新。"}
        </p>
        <div className="mt-6 flex flex-wrap gap-2">
          {(city.tags ?? []).map((tag) => (
            <span
              key={tag}
              className="rounded-full border border-line px-3 py-1.5 text-[12px] text-ink-soft"
            >
              {tag}
            </span>
          ))}
          {city.bestSeason && (
            <span className="rounded-full border border-line px-3 py-1.5 text-[12px] text-ink-soft">
              最佳季节 · {city.bestSeason}
            </span>
          )}
          {city.recommendedDays && (
            <span className="rounded-full border border-line px-3 py-1.5 text-[12px] text-ink-soft">
              建议 · {city.recommendedDays}
            </span>
          )}
        </div>
        <div className="mt-6">
          <SourceMetaLine meta={city} />
        </div>
        {weatherQuery.data ? (
          <div className="mt-6 flex max-w-2xl flex-wrap items-center gap-x-5 gap-y-2 rounded-2xl border border-line bg-paper/80 px-4 py-3 text-[12px] text-ink-soft backdrop-blur">
            <span className="inline-flex items-center gap-2 font-medium text-ink">
              <CloudSun size={16} className="text-dai" />
              {weatherQuery.data.current.text ?? "天气待更新"}
              {typeof weatherQuery.data.current.temperature === "number" &&
                ` · ${weatherQuery.data.current.temperature}℃`}
            </span>
            {typeof weatherQuery.data.current.feelsLike === "number" && (
              <span>体感 {weatherQuery.data.current.feelsLike}℃</span>
            )}
            {weatherQuery.data.forecast.days[0] && (
              <span>
                今日 {weatherQuery.data.forecast.days[0].minimumTemperature ?? "—"}–
                {weatherQuery.data.forecast.days[0].maximumTemperature ?? "—"}℃
              </span>
            )}
            <span className="text-ink-faint">
              和风天气 ·{" "}
              {weatherQuery.data.current.observedAt
                ? `观测于 ${formatWeatherTime(weatherQuery.data.current.observedAt)}`
                : "近实时数据"}
            </span>
          </div>
        ) : weatherQuery.error && isServiceUnavailable(weatherQuery.error) ? (
          <p className="mt-5 text-[11px] text-ink-faint">
            天气数据源未配置；配置后将在这里显示观测时间与七日预报。
          </p>
        ) : null}
      </header>

      <section className="py-10">
        <div className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <p className="text-[12px] tracking-[0.2em] text-ink-faint">
              LIVE CITY INDEX
            </p>
            <h2 className="mt-2 font-serif text-3xl">值得停下来的地方</h2>
            <p className="mt-2 text-[13px] text-ink-faint">
              数据来自服务端供应商；营业时间和价格请以现场及官方渠道为准。
            </p>
          </div>
          <div className="scrollbar-none flex gap-2 overflow-x-auto">
            {CATEGORIES.map((item) => (
              <button
                key={item.value}
                type="button"
                onClick={() => setCategory(item.value)}
                className={`shrink-0 rounded-full border px-4 py-2 text-[12px] ${
                  category === item.value
                    ? "border-dai bg-dai text-paper"
                    : "border-line text-ink-soft hover:border-ink-faint"
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>

        {notice && (
          <p className="mt-5 rounded-xl bg-paper-dim px-4 py-3 text-[12px] text-ink-soft" role="status">
            {notice}
          </p>
        )}

        {refreshStatus === "UPDATING" && places.length > 0 && (
          <p
            className="mt-5 rounded-xl bg-[#D99B28]/10 px-4 py-3 text-[12px] text-[#7E5B19]"
            role="status"
          >
            {places.length > 0
              ? "正在后台更新地点信息，当前先展示上一次缓存。"
              : "已开始从高德同步这座城市的景点、美食与体验，页面会自动刷新。"}
          </p>
        )}

        {placesQuery.isPending ? (
          <div className="mt-8">
            <PlaceSyncState
              title="正在准备城市地点"
              description="正在确认本地缓存与数据源状态，请稍候。"
            />
          </div>
        ) : placesQuery.error ? (
          <div className="mt-8">
            <ErrorState
              title={
                isServiceUnavailable(placesQuery.error)
                  ? "实时地点数据源尚未配置"
                  : "地点列表暂时不可用"
              }
              message={
                isServiceUnavailable(placesQuery.error)
                  ? "请在管理台配置高德 Web Service Key。当前不会使用演示数据替代真实结果。"
                  : getApiError(placesQuery.error)
              }
              onRetry={() => void placesQuery.refetch()}
            />
          </div>
        ) : places.length === 0 ? (
          <div className="mt-8">
            {refreshStatus === "PROVIDER_NOT_CONFIGURED" ? (
              <ErrorState
                title="实时地点数据源尚未配置"
                message="请在服务端设置高德 Web Service Key。当前不会用演示数据替代真实结果。"
              />
            ) : refreshStatus === "UPDATING" ? (
              <PlaceSyncState />
            ) : (
              <EmptyState
                title="还没有同步到地点"
                description="当前类别没有可展示的真实结果，可稍后重试或让管理员重新发起同步。"
              />
            )}
          </div>
        ) : (
          <motion.div layout className="mt-8 grid gap-5 md:grid-cols-2">
            {places.map((place, index) => (
              <PlaceCard
                key={place.id}
                place={place}
                index={index}
                refreshing={
                  refreshMutation.isPending &&
                  refreshMutation.variables === place.id
                }
                onRefresh={() => refreshMutation.mutate(place.id)}
              />
            ))}
          </motion.div>
        )}
      </section>
    </main>
  );
}

function PlaceCard({
  place,
  index,
  refreshing,
  onRefresh,
}: {
  place: Place;
  index: number;
  refreshing: boolean;
  onRefresh: () => void;
}) {
  const photo = place.photos?.[0]?.url;
  const facts = useMemo(
    () =>
      [
        place.openingHours && { icon: Clock3, text: place.openingHours },
        (place.priceText || place.ticketPrice !== null) && {
          icon: Ticket,
          text:
            place.priceText ??
            (place.ticketPrice === 0
              ? "免费"
              : place.ticketPrice !== undefined
                ? `约 ¥${place.ticketPrice}`
                : "价格待核验"),
        },
        typeof place.rating === "number" && {
          icon: Star,
          text: `${place.rating.toFixed(1)} 分`,
        },
      ].filter(Boolean) as Array<{ icon: typeof Clock3; text: string }>,
    [place],
  );

  return (
    <motion.article
      initial={{ opacity: 0, y: 14 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: Math.min(index * 0.04, 0.28) }}
      className="group overflow-hidden rounded-2xl border border-line bg-paper shadow-card"
    >
      {photo ? (
        <div className="relative h-44 overflow-hidden bg-paper-dim">
          {/* 外部图片地址由后端供应商返回，不在前端重新托管。 */}
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src={photo}
            alt={place.name}
            className="h-full w-full object-cover transition-transform duration-700 group-hover:scale-[1.025]"
          />
          <span className="absolute left-4 top-4 rounded-full bg-paper/90 px-3 py-1 text-[11px] text-ink backdrop-blur">
            {categoryLabel(place.category)}
          </span>
        </div>
      ) : (
        <div className="relative flex h-28 items-end overflow-hidden bg-dai px-5 pb-4 text-paper">
          <span className="absolute -right-2 -top-8 font-serif text-[120px] leading-none text-paper/10">
            {place.name.charAt(0)}
          </span>
          <span className="text-[11px] tracking-[0.2em] text-paper/60">
            {categoryLabel(place.category)}
          </span>
        </div>
      )}
      <div className="p-5">
        <div className="flex items-start justify-between gap-4">
          <div>
            <h3 className="font-serif text-xl">{place.name}</h3>
            {place.address && (
              <p className="mt-1 flex items-start gap-1.5 text-[12px] leading-5 text-ink-faint">
                <MapPin size={13} className="mt-1 shrink-0" />
                {place.address}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onRefresh}
            disabled={refreshing}
            title="重新核验地点信息"
            className="rounded-full border border-line p-2 text-ink-faint transition-colors hover:border-ink-faint hover:text-ink disabled:opacity-50"
          >
            {refreshing ? (
              <LoaderCircle size={14} className="animate-spin" />
            ) : (
              <RefreshCw size={14} />
            )}
          </button>
        </div>
        {place.description && (
          <p className="mt-4 line-clamp-3 text-[13px] leading-6 text-ink-soft">
            {place.description}
          </p>
        )}
        {facts.length > 0 && (
          <div className="mt-4 flex flex-wrap gap-x-4 gap-y-2 border-t border-line pt-4">
            {facts.map(({ icon: Icon, text }) => (
              <span
                key={text}
                className="inline-flex items-center gap-1.5 text-[11px] text-ink-soft"
              >
                <Icon size={13} className="text-ink-faint" />
                {text}
              </span>
            ))}
          </div>
        )}
        {place.reservationNotice && (
          <p className="mt-4 flex gap-2 rounded-xl bg-seal/[0.055] px-3 py-2.5 text-[11px] leading-5 text-seal">
            <Sparkles size={13} className="mt-0.5 shrink-0" />
            {place.reservationNotice}
          </p>
        )}
        {place.latestVerification && (
          <VerificationPanel verification={place.latestVerification} />
        )}
        <div className="mt-4 flex items-end justify-between gap-3">
          <SourceMetaLine meta={place} compact />
          {place.officialUrl && (
            <a
              href={place.officialUrl}
              target="_blank"
              rel="noreferrer"
              className="shrink-0 text-ink-faint hover:text-ink"
              aria-label={`打开${place.name}官网`}
            >
              <ExternalLink size={14} />
            </a>
          )}
        </div>
      </div>
    </motion.article>
  );
}

function VerificationPanel({
  verification,
}: {
  verification: NonNullable<Place["latestVerification"]>;
}) {
  const trusted =
    verification.status === "PUBLISHED" && verification.citations.length > 0;
  return (
    <details className="group/verify mt-4 overflow-hidden rounded-xl border border-line bg-[#F7F8F5]">
      <summary className="flex cursor-pointer list-none items-center gap-2 px-3.5 py-3 text-[11px] font-medium text-ink">
        {trusted ? (
          <ShieldCheck size={14} className="text-ok" />
        ) : (
          <Sparkles size={14} className="text-[#A47218]" />
        )}
        <span className="flex-1">
          {trusted ? "可信来源核验" : "AI 整理 · 待核验"}
        </span>
        <span className="font-normal text-ink-faint">
          {formatWeatherTime(verification.verifiedAt)}
        </span>
        <ChevronDown
          size={13}
          className="text-ink-faint transition-transform group-open/verify:rotate-180"
        />
      </summary>
      <div className="border-t border-line px-3.5 py-3">
        {verification.summary && (
          <p className="text-[12px] leading-6 text-ink-soft">
            {verification.summary}
          </p>
        )}
        {verification.citations.length > 0 ? (
          <div className="mt-3 flex flex-wrap gap-2">
            {verification.citations.map((citation) => (
              <a
                key={citation.url}
                href={citation.url}
                target="_blank"
                rel="noreferrer"
                className="inline-flex max-w-full items-center gap-1.5 rounded-full border border-line bg-paper px-3 py-1.5 text-[10px] text-dai transition-colors hover:border-dai/40"
              >
                <span className="truncate">{citation.title}</span>
                <ExternalLink size={10} className="shrink-0" />
              </a>
            ))}
          </div>
        ) : (
          <p className="mt-2 text-[10px] text-[#8B671F]">
            尚未匹配到可信域名引用，请在管理台人工复核后再作为确定事实使用。
          </p>
        )}
      </div>
    </details>
  );
}

function categoryLabel(category: PlaceCategory) {
  return (
    {
      ATTRACTION: "景点",
      FOOD: "美食",
      EXPERIENCE: "体验",
      HOTEL: "住宿",
    }[category] ?? category
  );
}

function formatWeatherTime(value: string) {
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
