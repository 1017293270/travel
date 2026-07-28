"use client";

import { motion } from "framer-motion";
import type { Traveler, Vote } from "@/lib/data";
import Avatar from "./Avatar";

const OPTIONS: { value: Vote; label: string }[] = [
  { value: "want", label: "很想去" },
  { value: "maybe", label: "可以考虑" },
  { value: "no", label: "暂时不去" },
];

const selectedCls: Record<Vote, string> = {
  want: "bg-seal text-paper border-seal",
  maybe: "bg-transparent text-ok border-ok",
  no: "bg-transparent text-ink-faint border-ink-faint",
};

/**
 * 三态选择器「很想去 / 可以考虑 / 暂时不去」。
 * 再点同一态取消；otherVote 非空时在对应胶囊旁标注对方迷你头像。
 */
export default function VotePill({
  value,
  onChange,
  otherVote,
  other,
  compact = false,
}: {
  value: Vote | null;
  onChange: (v: Vote | null) => void;
  otherVote?: Vote | null;
  other?: Pick<Traveler, "name" | "color">;
  compact?: boolean;
}) {
  return (
    <div
      className="flex flex-wrap items-center gap-2"
      role="group"
      aria-label="想去程度"
    >
      {OPTIONS.map((opt) => {
        const selected = value === opt.value;
        const hasOther = otherVote === opt.value && other;
        return (
          <span key={opt.value} className="relative inline-flex">
            <motion.button
              type="button"
              whileTap={{ scale: 0.96 }}
              aria-pressed={selected}
              onClick={() => onChange(selected ? null : opt.value)}
              className={`rounded-full border transition-colors duration-200 ${
                compact ? "px-3 py-1 text-[12px]" : "px-3.5 py-1.5 text-[13px]"
              } ${
                selected
                  ? selectedCls[opt.value]
                  : "border-line text-ink-soft hover:border-ink-faint"
              }`}
            >
              {opt.label}
            </motion.button>
            {hasOther && (
              <span className="absolute -right-1.5 -top-1.5">
                <Avatar traveler={other} size="xs" ring />
              </span>
            )}
          </span>
        );
      })}
    </div>
  );
}
