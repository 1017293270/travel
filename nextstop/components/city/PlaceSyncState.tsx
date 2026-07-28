"use client";

import { MapPin, Sparkles, UtensilsCrossed } from "lucide-react";
import { motion, useReducedMotion } from "framer-motion";
import { EASE } from "@/lib/motion";

const INDEX_ROWS = [
  { label: "景点", icon: MapPin, lineWidth: "w-20" },
  { label: "美食", icon: UtensilsCrossed, lineWidth: "w-14" },
  { label: "体验", icon: Sparkles, lineWidth: "w-[4.5rem]" },
] as const;

const rows = {
  hidden: {},
  visible: {
    transition: {
      staggerChildren: 0.12,
    },
  },
};

const row = {
  hidden: { opacity: 0, y: 6 },
  visible: {
    opacity: 1,
    y: 0,
    transition: { duration: 0.6, ease: EASE },
  },
};

export default function PlaceSyncState({
  title = "正在同步地点",
  description = "首次同步通常需要几秒，完成后页面会自动刷新。",
}: {
  title?: string;
  description?: string;
}) {
  const reduce = useReducedMotion();

  return (
    <motion.div
      initial={reduce ? false : { opacity: 0, y: 20 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: reduce ? 0 : 0.75, ease: EASE }}
      className="min-h-[240px] rounded-2xl border border-dashed border-line bg-paper-dim/30 px-4 py-10 text-center sm:px-6 sm:py-12"
      role="status"
      aria-live="polite"
      aria-busy="true"
    >
      <div
        className="relative mx-auto h-24 w-52 max-w-[80vw] sm:w-56"
        aria-hidden="true"
      >
        <motion.div
          variants={rows}
          initial={reduce ? false : "hidden"}
          animate="visible"
          className="space-y-1.5"
        >
          {INDEX_ROWS.map(({ label, icon: Icon, lineWidth }) => (
            <motion.div
              key={label}
              variants={row}
              className="flex h-7 items-center gap-2 rounded-lg border border-line bg-paper px-2.5 shadow-card"
            >
              <Icon size={12} strokeWidth={1.7} className="shrink-0 text-dai" />
              <span className="w-7 text-left text-[10px] text-ink-soft">
                {label}
              </span>
              <span
                className={`h-px ${lineWidth} rounded-full bg-line`}
              />
              <span className="ml-auto h-1.5 w-1.5 rounded-full bg-dai/25" />
            </motion.div>
          ))}
        </motion.div>

        <div className="absolute bottom-0 left-1/2 h-px w-24 -translate-x-1/2 border-t border-dashed border-ink-faint/35">
          <motion.span
            className="absolute -top-[3px] left-1/2 h-1.5 w-1.5 -translate-x-1/2 rounded-full bg-seal"
            initial={reduce ? false : { x: -48, opacity: 0 }}
            animate={
              reduce
                ? { x: 0, opacity: 0.8 }
                : { x: [-48, 48], opacity: [0, 0.9, 0.9, 0] }
            }
            transition={
              reduce
                ? { duration: 0 }
                : {
                    duration: 1.6,
                    ease: "linear",
                    times: [0, 0.18, 0.82, 1],
                    repeat: Number.POSITIVE_INFINITY,
                    repeatDelay: 1,
                  }
            }
          />
        </div>
      </div>

      <h2 className="mt-5 font-serif text-xl">{title}</h2>
      <p className="mx-auto mt-2 max-w-md text-[13px] leading-6 text-ink-faint">
        {description}
      </p>
      <p className="mt-2 text-[11px] text-ink-faint/75">
        页面会每 5 秒自动检查一次
      </p>
    </motion.div>
  );
}
