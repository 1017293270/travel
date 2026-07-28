"use client";

import Link from "next/link";
import { motion, useReducedMotion } from "framer-motion";
import { Check } from "lucide-react";
import { travelers, trip } from "@/lib/data";
import Avatar from "@/components/Avatar";
import RouteArt from "./RouteArt";
import { EASE, staggerParent, fadeUpChild, inViewOnce } from "@/lib/motion";

const STEPS = [
  { label: "填写偏好", status: "两个人都已填写", done: true },
  { label: "探索目的地", status: "11 座城市待表态", done: false, current: true },
  { label: "匹配揭晓", status: "找到 2 座共同喜欢", done: false },
  { label: "制定行程", status: "大理 · 5 天", done: false },
];

export default function HomeView() {
  const reduce = useReducedMotion();
  return (
    <main className="mx-auto max-w-[1200px] px-5 md:px-8">
      {/* 开场区 */}
      <section className="grid min-h-[88dvh] items-center gap-10 py-16 md:grid-cols-[1.05fr_1fr] md:py-0">
        <div>
          <motion.p
            initial={reduce ? false : { opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.36, ease: EASE }}
            className="text-[13px] tracking-[0.2em] text-ink-faint"
          >
            双人旅行协作空间
          </motion.p>
          <motion.h1
            initial={reduce ? false : { opacity: 0, y: 24 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.42, ease: EASE, delay: 0.08 }}
            className="mt-5 font-serif text-4xl leading-[1.15] tracking-wide md:text-5xl"
          >
            我们的共同决定，
            <br />
            是下一站。
          </motion.h1>
          <motion.p
            initial={reduce ? false : { opacity: 0, y: 24 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.42, ease: EASE, delay: 0.16 }}
            className="mt-6 text-[15px] leading-[1.8] text-ink-soft"
          >
            不用迁就，找到两个人都想去的地方。
          </motion.p>
          <motion.div
            initial={reduce ? false : { opacity: 0, y: 24 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.42, ease: EASE, delay: 0.24 }}
            className="mt-10 flex flex-wrap items-center gap-4"
          >
            <Link
              href="/start"
              className="rounded-full bg-seal px-7 py-3 text-[15px] text-paper transition-colors duration-200 hover:bg-seal-deep active:scale-[0.98]"
            >
              创建旅行房间
            </Link>
            <Link
              href="/explore"
              className="rounded-full border border-line px-7 py-3 text-[15px] text-ink transition-colors duration-200 hover:border-ink-faint active:scale-[0.98]"
            >
              体验示例
            </Link>
          </motion.div>
        </div>
        <div className="order-first md:order-none">
          <RouteArt />
        </div>
      </section>

      {/* 这趟旅行走到哪了 */}
      <motion.section
        variants={staggerParent}
        initial="hidden"
        whileInView="show"
        viewport={inViewOnce}
        className="border-t border-line py-16 md:py-24"
      >
        <motion.h2 variants={fadeUpChild} className="text-xl font-[630]">
          这趟旅行走到哪了
        </motion.h2>
        <div className="mt-10 grid gap-8 md:grid-cols-4 md:gap-6">
          {STEPS.map((s, i) => (
            <motion.div key={s.label} variants={fadeUpChild} className="relative">
              <div className="flex items-center gap-3">
                <span
                  className={`flex h-8 w-8 items-center justify-center rounded-full border ${
                    s.done
                      ? "border-dai bg-dai text-paper"
                      : s.current
                        ? "border-seal text-seal"
                        : "border-line text-ink-faint"
                  }`}
                >
                  {s.done ? (
                    <Check size={15} strokeWidth={1.75} />
                  ) : (
                    <span className="text-[13px] tabular-nums">{i + 1}</span>
                  )}
                </span>
                <span
                  className={`text-[15px] ${
                    s.current ? "font-[630] text-seal" : s.done ? "text-ink" : "text-ink-faint"
                  }`}
                >
                  {s.label}
                </span>
              </div>
              <p className="mt-3 pl-11 text-[13px] text-ink-faint">{s.status}</p>
            </motion.div>
          ))}
        </div>
      </motion.section>

      {/* 两个人的旅行偏好 */}
      <motion.section
        variants={staggerParent}
        initial="hidden"
        whileInView="show"
        viewport={inViewOnce}
        className="border-t border-line py-16 md:py-24"
      >
        <motion.h2 variants={fadeUpChild} className="text-xl font-[630]">
          两个人的旅行偏好
        </motion.h2>
        <div className="mt-10 grid gap-6 md:grid-cols-2">
          {travelers.map((t) => (
            <motion.div
              key={t.id}
              variants={fadeUpChild}
              className="rounded-2xl border-t-2 bg-paper p-7 shadow-card"
              style={{ borderTopColor: t.color }}
            >
              <div className="flex items-center gap-4">
                <Avatar traveler={t} size="lg" />
                <div>
                  <p className="text-[16px] font-[630]">{t.name}</p>
                  <p className="mt-0.5 text-[13px] text-ink-faint">{t.city}出发</p>
                </div>
              </div>
              <p className="mt-5 text-[15px] leading-[1.8] text-ink-soft">{t.pace}</p>
              <div className="mt-5 flex flex-wrap gap-2">
                {t.interests.map((tag) => (
                  <span
                    key={tag}
                    className="rounded-full border border-line px-3 py-1 text-[13px] text-ink-soft"
                  >
                    {tag}
                  </span>
                ))}
              </div>
            </motion.div>
          ))}
        </div>
        <motion.p variants={fadeUpChild} className="mt-8 text-[13px] text-ink-faint">
          {trip.name} · {trip.dates} · 人均预算 ¥{trip.budget}
        </motion.p>
      </motion.section>
    </main>
  );
}
