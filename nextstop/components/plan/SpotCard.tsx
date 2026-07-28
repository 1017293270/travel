"use client";

import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { ArrowDown, ArrowUp, CalendarPlus, X } from "lucide-react";
import { planMeta, type Spot } from "@/lib/data";
import { EASE } from "@/lib/motion";

const TYPE_COLOR = { 景点: "#2E4A45", 美食: "#C2402A", 体验: "#3E7C4F" } as const;

/**
 * 行程卡片。候选池里提供「加入第 X 天」菜单；日程里提供上下移动与移出。
 * 卡片本身挂 layoutId，在候选池与日程之间切换时由 framer-motion 做共享元素过渡。
 */
export default function SpotCard({
  spot,
  inPool,
  isFirst,
  isLast,
  onAdd,
  onRemove,
  onMove,
}: {
  spot: Spot;
  inPool: boolean;
  isFirst?: boolean;
  isLast?: boolean;
  onAdd?: (day: number) => void;
  onRemove?: () => void;
  onMove?: (dir: -1 | 1) => void;
}) {
  const [menuOpen, setMenuOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!menuOpen) return;
    const close = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setMenuOpen(false);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, [menuOpen]);

  return (
    <motion.div
      layout
      layoutId={spot.id}
      transition={{ type: "spring", stiffness: 500, damping: 35 }}
      className="relative rounded-2xl bg-paper p-4 shadow-card"
    >
      <div className="flex items-start gap-3">
        <span
          className="mt-1.5 h-2.5 w-2.5 shrink-0 rounded-[3px]"
          style={{ backgroundColor: TYPE_COLOR[spot.type] }}
          title={spot.type}
        />
        <div className="min-w-0 flex-1">
          <p className="text-[14px] text-ink">{spot.name}</p>
          <p className="mt-0.5 text-[12px] text-ink-faint tabular-nums">
            {spot.hours}h{spot.cost > 0 ? ` · ¥${spot.cost}/人` : " · 免费"}
          </p>
        </div>

        {inPool ? (
          <div ref={ref} className="relative">
            <button
              onClick={() => setMenuOpen((o) => !o)}
              className="flex items-center gap-1 rounded-full border border-line px-3 py-1 text-[12px] text-dai transition-colors hover:border-dai"
            >
              <CalendarPlus size={13} strokeWidth={1.75} />
              加入
            </button>
            <AnimatePresence>
              {menuOpen && (
                <motion.div
                  initial={{ opacity: 0, y: -6 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -6 }}
                  transition={{ duration: 0.18, ease: EASE }}
                  className="absolute right-0 z-30 mt-2 w-36 rounded-2xl border border-line bg-paper p-1.5 shadow-card"
                >
                  {planMeta.days.map((d, i) => (
                    <button
                      key={d}
                      onClick={() => {
                        onAdd?.(i + 1);
                        setMenuOpen(false);
                      }}
                      className="block w-full rounded-lg px-3 py-2 text-left text-[13px] text-ink-soft transition-colors hover:bg-paper-dim"
                    >
                      第 {i + 1} 天 · {d.slice(0, 4)}
                    </button>
                  ))}
                </motion.div>
              )}
            </AnimatePresence>
          </div>
        ) : (
          <div className="flex items-center gap-1">
            <button
              onClick={() => onMove?.(-1)}
              disabled={isFirst}
              aria-label="上移"
              className="rounded-full p-1.5 text-ink-faint transition-colors hover:bg-paper-dim hover:text-ink disabled:opacity-30"
            >
              <ArrowUp size={14} strokeWidth={1.75} />
            </button>
            <button
              onClick={() => onMove?.(1)}
              disabled={isLast}
              aria-label="下移"
              className="rounded-full p-1.5 text-ink-faint transition-colors hover:bg-paper-dim hover:text-ink disabled:opacity-30"
            >
              <ArrowDown size={14} strokeWidth={1.75} />
            </button>
            <button
              onClick={onRemove}
              aria-label="移回候选池"
              className="rounded-full p-1.5 text-ink-faint transition-colors hover:bg-paper-dim hover:text-seal"
            >
              <X size={14} strokeWidth={1.75} />
            </button>
          </div>
        )}
      </div>
    </motion.div>
  );
}
