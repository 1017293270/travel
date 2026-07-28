"use client";

import { motion, useReducedMotion } from "framer-motion";
import type { Spot } from "@/lib/data";
import { EASE } from "@/lib/motion";

/**
 * 当日路线：按顺序把 spots 连成折线并标记序号。
 * 增删/排序时 key 变化触发 pathLength 重绘。
 */
export default function DayRoute({ spots }: { spots: Spot[] }) {
  const reduce = useReducedMotion();
  if (spots.length === 0) return null;

  const W = 600;
  const H = 56;
  const pad = 28;
  const n = spots.length;
  const pts = spots.map((_, i) => ({
    x: n === 1 ? W / 2 : pad + (i * (W - pad * 2)) / (n - 1),
    y: H / 2 + (i % 2 === 0 ? -7 : 7),
  }));
  const d = pts.map((p, i) => `${i === 0 ? "M" : "L"} ${p.x} ${p.y}`).join(" ");
  const signature = spots.map((s) => s.id).join("|");

  return (
    <div className="mt-4 border-t border-line pt-3">
      <p className="mb-1 text-[11px] tracking-[0.2em] text-ink-faint">当日路线</p>
      <svg viewBox={`0 0 ${W} ${H}`} className="h-14 w-full" aria-hidden>
        <motion.path
          key={signature}
          d={d}
          fill="none"
          stroke="#5A655F"
          strokeWidth={1.5}
          strokeDasharray="5 6"
          initial={reduce ? { pathLength: 1 } : { pathLength: 0 }}
          animate={{ pathLength: 1 }}
          transition={{ duration: 0.6, ease: EASE }}
        />
        {pts.map((p, i) => (
          <g key={spots[i].id} transform={`translate(${p.x},${p.y})`}>
            <circle r={9} fill="#2E4A45" />
            <text
              textAnchor="middle"
              dy={3.5}
              fontSize={10}
              fill="#FAFAF8"
              style={{ fontVariantNumeric: "tabular-nums" }}
            >
              {i + 1}
            </text>
          </g>
        ))}
      </svg>
    </div>
  );
}
