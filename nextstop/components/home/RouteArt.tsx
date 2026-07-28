"use client";

import { useReducedMotion, motion } from "framer-motion";
import Avatar from "@/components/Avatar";
import { travelers } from "@/lib/data";

/**
 * 首页路线图：虚线从「上海 31.2°N」蜿蜒到「?」。
 * 绘制入场用一块 paper 色遮罩 rect 从左向右滑开（只动 transform），
 * 虚线本身挂 .route-dash 呼吸（全站唯一无限循环动效）。
 */
export default function RouteArt() {
  const reduce = useReducedMotion();
  return (
    <svg viewBox="0 0 520 400" className="h-auto w-full" aria-hidden>
      <defs>
        <linearGradient id="fade" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#5A655F" stopOpacity={0.9} />
          <stop offset="100%" stopColor="#C2402A" stopOpacity={0.9} />
        </linearGradient>
      </defs>

      <path
        d="M 48 312 C 130 190, 190 350, 268 232 C 330 140, 400 190, 468 96"
        fill="none"
        stroke="url(#fade)"
        strokeWidth={2}
        strokeDasharray="7 9"
        strokeLinecap="round"
        className="route-dash"
      />

      {/* 起点：上海 */}
      <g transform="translate(48,312)">
        <circle r={5} fill="#2E4A45" />
        <text x={0} y={28} fontSize={12} fill="#5A655F" textAnchor="middle">
          上海 31.2°N
        </text>
      </g>

      {/* 终点：? */}
      <g transform="translate(468,96)">
        <motion.g
          initial={reduce ? { opacity: 1 } : { opacity: 0, scale: 0.6 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ delay: reduce ? 0 : 1.2, duration: 0.4 }}
        >
          <circle r={16} fill="none" stroke="#C2402A" strokeWidth={1.5} strokeDasharray="3 4" />
          <text textAnchor="middle" dy={6} fontSize={18} fill="#C2402A" className="font-serif">
            ?
          </text>
        </motion.g>
      </g>

      {/* 两个头像沿路线就位 */}
      {[
        { t: travelers[0], x: 165, y: 285, d: 0.7 },
        { t: travelers[1], x: 336, y: 178, d: 0.95 },
      ].map(({ t, x, y, d }) => (
        <g key={t.id} transform={`translate(${x},${y})`}>
          <motion.g
            initial={reduce ? { opacity: 1 } : { opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: reduce ? 0 : d, duration: 0.4 }}
          >
            <foreignObject x={-16} y={-16} width={32} height={32}>
              <Avatar traveler={t} size="sm" ring />
            </foreignObject>
          </motion.g>
        </g>
      ))}

      {/* 绘制入场遮罩 */}
      {!reduce && (
        <motion.rect
          x={0}
          y={0}
          width={540}
          height={400}
          fill="#FAFAF8"
          initial={{ x: 0 }}
          animate={{ x: 560 }}
          transition={{ duration: 1.3, ease: [0.16, 1, 0.3, 1], delay: 0.1 }}
        />
      )}
    </svg>
  );
}
