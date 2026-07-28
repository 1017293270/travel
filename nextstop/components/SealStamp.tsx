"use client";

import { motion, useReducedMotion } from "framer-motion";

/**
 * 朱砂印章。盖章动效：scale 2.4 → 1，rotate 4° → -8°，spring。
 * 仅用于「共同喜欢 / 同行」「成行」两个语义。
 */
export default function SealStamp({
  text,
  delay = 0,
  size = "md",
  className = "",
}: {
  text: string;
  delay?: number;
  size?: "sm" | "md" | "lg";
  className?: string;
}) {
  const reduce = useReducedMotion();
  const pad =
    size === "lg"
      ? "h-20 w-20 text-xl"
      : size === "sm"
        ? "h-9 w-9 text-[13px]"
        : "h-14 w-14 text-base";
  return (
    <motion.span
      initial={reduce ? { opacity: 1, scale: 1, rotate: -8 } : { scale: 2.4, opacity: 0, rotate: 4 }}
      animate={{ scale: 1, opacity: 1, rotate: -8 }}
      transition={{ delay, type: "spring", stiffness: 300, damping: 18 }}
      className={`seal-stamp ${pad} ${className}`}
    >
      {text}
    </motion.span>
  );
}
