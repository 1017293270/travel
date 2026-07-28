"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { AnimatePresence, motion } from "framer-motion";
import {
  ArrowLeft,
  CalendarDays,
  ChevronDown,
  Clock3,
  Wallet,
} from "lucide-react";
import {
  cities as allCities,
  travelers,
  votes,
  type City,
  type Province,
  type Vote,
} from "@/lib/data";
import SealStamp from "@/components/SealStamp";
import VotePill from "@/components/VotePill";
import { EASE, staggerParent, fadeUpChild, inViewOnce } from "@/lib/motion";

const partner = travelers[1];

export default function ProvinceView({
  province,
  focusCity,
}: {
  province: Province;
  focusCity: string | null;
}) {
  const list = allCities.filter((c) => c.provinceId === province.id);

  useEffect(() => {
    if (!focusCity) return;
    const el = document.getElementById(`city-${focusCity}`);
    if (el) el.scrollIntoView({ behavior: "smooth", block: "start" });
  }, [focusCity]);

  return (
    <main className="mx-auto max-w-[1200px] px-5 md:px-8">
      <header className="py-12 md:py-16">
        <Link
          href="/explore"
          className="inline-flex items-center gap-1.5 text-[13px] text-ink-faint transition-colors hover:text-ink"
        >
          <ArrowLeft size={15} strokeWidth={1.75} />
          返回探索
        </Link>
        <div className="mt-6 flex items-end gap-5">
          <h1 className="font-serif text-4xl leading-[1.15] tracking-wide md:text-5xl">
            {province.name}
          </h1>
          <SealStamp text={province.short} size="sm" delay={0.2} />
        </div>
        <p className="mt-4 text-[15px] leading-[1.8] text-ink-soft">{province.intro}</p>
      </header>

      <motion.div
        variants={staggerParent}
        initial="hidden"
        whileInView="show"
        viewport={inViewOnce}
        className="flex flex-col gap-8 pb-10"
      >
        {list.map((c) => (
          <motion.div key={c.id} variants={fadeUpChild}>
            <CityCard city={c} theme={province.theme} autoOpen={focusCity === c.id} />
          </motion.div>
        ))}
      </motion.div>

      <div className="flex justify-center border-t border-line py-14">
        <Link
          href="/match"
          className="rounded-full bg-seal px-8 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep active:scale-[0.98]"
        >
          看起来不错，去揭晓匹配
        </Link>
      </div>
    </main>
  );
}

const TYPE_COLOR = { 景点: "#2E4A45", 美食: "#C2402A", 体验: "#3E7C4F" } as const;

function CityCard({
  city,
  theme,
  autoOpen,
}: {
  city: City;
  theme: string;
  autoOpen: boolean;
}) {
  const [open, setOpen] = useState(autoOpen);
  const [myVote, setMyVote] = useState<Vote | null>(votes[city.id]?.lan ?? null);

  return (
    <article
      id={`city-${city.id}`}
      className="scroll-mt-24 overflow-hidden rounded-2xl bg-paper shadow-card"
    >
      <div className="grid md:grid-cols-[340px_1fr]">
        {/* 16:10 主题色块 */}
        <div
          className="relative aspect-[16/10] overflow-hidden md:aspect-auto md:min-h-[280px]"
          style={{
            background: `linear-gradient(135deg, ${theme} 0%, ${theme}CC 100%)`,
          }}
        >
          <span
            className="pointer-events-none absolute -bottom-8 -left-2 select-none font-serif leading-none text-paper"
            style={{ fontSize: 180, opacity: 0.3 }}
          >
            {city.name.charAt(0)}
          </span>
          <span className="absolute bottom-4 right-5 text-[12px] tracking-[0.2em] text-paper/80 tabular-nums">
            {city.coords[1].toFixed(1)}°N {city.coords[0].toFixed(1)}°E
          </span>
          <span className="absolute left-5 top-4 text-[11px] tracking-[0.2em] text-paper/80">
            {city.pinyin}
          </span>
        </div>

        {/* 内容 */}
        <div className="p-6 md:p-8">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <h2 className="font-serif text-2xl">{city.name}</h2>
              <p className="mt-2 text-[14px] leading-[1.8] text-ink-soft">{city.tagline}</p>
            </div>
            <VotePill
              value={myVote}
              onChange={setMyVote}
              otherVote={votes[city.id]?.yu}
              other={partner}
              compact
            />
          </div>

          <div className="mt-5 grid gap-2 text-[13px] text-ink-soft sm:grid-cols-3">
            <span className="flex items-center gap-2">
              <CalendarDays size={15} strokeWidth={1.75} className="text-ink-faint" />
              {city.bestSeason}
            </span>
            <span className="flex items-center gap-2">
              <Clock3 size={15} strokeWidth={1.75} className="text-ink-faint" />
              建议 {city.days}
            </span>
            <span className="flex items-center gap-2">
              <Wallet size={15} strokeWidth={1.75} className="text-ink-faint" />
              {city.budget}
            </span>
          </div>

          <div className="mt-4 flex flex-wrap gap-2">
            {city.pace.map((t) => (
              <span
                key={t}
                className="rounded-full border border-line px-3 py-1 text-[12px] text-ink-soft"
              >
                {t}
              </span>
            ))}
          </div>

          <button
            onClick={() => setOpen((o) => !o)}
            aria-expanded={open}
            className="mt-6 flex items-center gap-1.5 text-[13px] text-dai transition-colors hover:text-ink"
          >
            看点与美食（{city.spots.length}）
            <motion.span animate={{ rotate: open ? 180 : 0 }} transition={{ duration: 0.28, ease: EASE }}>
              <ChevronDown size={15} strokeWidth={1.75} />
            </motion.span>
          </button>

          <AnimatePresence initial={false}>
            {open && (
              <motion.div
                initial={{ height: 0, opacity: 0 }}
                animate={{ height: "auto", opacity: 1 }}
                exit={{ height: 0, opacity: 0 }}
                transition={{ duration: 0.32, ease: EASE }}
                className="overflow-hidden"
              >
                <ul className="mt-4 divide-y divide-line border-t border-line">
                  {city.spots.map((s) => (
                    <li key={s.id} className="flex items-baseline gap-3 py-3">
                      <span
                        className="mt-1 inline-block h-2.5 w-2.5 shrink-0 self-center rounded-[3px]"
                        style={{ backgroundColor: TYPE_COLOR[s.type] }}
                        title={s.type}
                      />
                      <div className="min-w-0 flex-1">
                        <p className="text-[14px] text-ink">
                          {s.name}
                          <span className="ml-3 text-[12px] text-ink-faint tabular-nums">
                            {s.hours}h{s.cost > 0 ? ` · ¥${s.cost}` : " · 免费"}
                          </span>
                        </p>
                        <p className="mt-1 text-[13px] leading-[1.7] text-ink-faint">{s.note}</p>
                      </div>
                    </li>
                  ))}
                </ul>
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </div>
    </article>
  );
}
