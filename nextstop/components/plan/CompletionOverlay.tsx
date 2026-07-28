"use client";

import { useEffect, useRef } from "react";
import Link from "next/link";
import { AnimatePresence, motion, useReducedMotion } from "framer-motion";
import { X } from "lucide-react";
import { planMeta, type Spot } from "@/lib/data";
import SealStamp from "@/components/SealStamp";

/** 完成仪式：全屏行程单 + 「成行」盖章 + 十月见。 */
export default function CompletionOverlay({
  open,
  cityName,
  daySpots,
  onClose,
}: {
  open: boolean;
  cityName: string;
  daySpots: (d: number) => Spot[];
  onClose: () => void;
}) {
  const reduce = useReducedMotion();
  const dialogRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const previousFocus = document.activeElement as HTMLElement | null;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    dialogRef.current?.focus();

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("keydown", onKeyDown);
      document.body.style.overflow = previousOverflow;
      previousFocus?.focus();
    };
  }, [onClose, open]);

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          ref={dialogRef}
          role="dialog"
          aria-modal="true"
          aria-labelledby="completion-title"
          tabIndex={-1}
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.36 }}
          className="fixed inset-0 z-50 overflow-y-auto bg-paper outline-none"
        >
          <button
            type="button"
            onClick={onClose}
            aria-label="关闭行程单"
            className="fixed right-5 top-5 z-10 flex h-10 w-10 items-center justify-center rounded-full border border-line bg-paper text-ink-soft transition-colors hover:border-ink-faint hover:text-ink"
          >
            <X size={18} strokeWidth={1.75} />
          </button>
          <div className="mx-auto flex min-h-full max-w-[640px] flex-col items-center justify-center px-5 py-16 text-center">
            <p className="text-[13px] tracking-[0.2em] text-ink-faint">行程单</p>
            <h2
              id="completion-title"
              className="mt-4 font-serif text-3xl tracking-wide"
            >
              {cityName} · {planMeta.days.length} 天
            </h2>
            <ul className="mt-10 w-full divide-y divide-line border-y border-line text-left">
              {planMeta.days.map((d, i) => {
                const list = daySpots(i + 1);
                return (
                  <li key={d} className="flex items-baseline justify-between gap-4 py-3.5">
                    <span className="text-[13px] text-ink-faint">第 {i + 1} 天</span>
                    <span className="text-[14px] text-ink">
                      {list.length > 0 ? `${list[0].name} 等 ${list.length} 项` : "留白一天"}
                    </span>
                  </li>
                );
              })}
            </ul>
            <div className="mt-12">
              <SealStamp text="成行" size="lg" delay={reduce ? 0 : 0.4} />
            </div>
            <motion.p
              initial={reduce ? { opacity: 1 } : { opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ delay: reduce ? 0 : 1.0, duration: 0.5 }}
              className="mt-8 font-serif text-xl text-ink-soft"
            >
              十月见。
            </motion.p>
            <Link
              href="/"
              className="mt-10 text-[13px] text-ink-faint underline-offset-4 hover:text-ink hover:underline"
            >
              返回共同空间
            </Link>
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
