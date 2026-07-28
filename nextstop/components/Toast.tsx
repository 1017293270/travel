"use client";

import { AnimatePresence, motion } from "framer-motion";
import { EASE } from "@/lib/motion";

/** 轻量 toast：固定底部居中，自动消失由调用方控制（visible=false）。 */
export default function Toast({ message, visible }: { message: string; visible: boolean }) {
  return (
    <AnimatePresence>
      {visible && (
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 8 }}
          transition={{ duration: 0.28, ease: EASE }}
          className="pointer-events-none fixed bottom-24 left-1/2 z-50 -translate-x-1/2"
        >
          <div className="rounded-full bg-ink px-5 py-2.5 text-[13px] text-paper shadow-card">
            {message}
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
