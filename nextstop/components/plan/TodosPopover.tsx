"use client";

import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { CheckSquare, Square } from "lucide-react";
import { todos as todoSeed } from "@/lib/data";
import { EASE } from "@/lib/motion";

/** 待办 popover：todos 数据，可勾选，点击外部关闭。 */
export default function TodosPopover() {
  const [todos, setTodos] = useState(todoSeed);
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, [open]);

  const remaining = todos.filter((t) => !t.done).length;

  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((o) => !o)}
        aria-expanded={open}
        aria-controls="trip-todo-list"
        aria-haspopup="true"
        className="flex items-center gap-2 rounded-full border border-line px-4 py-2 text-[13px] text-ink-soft transition-colors hover:border-ink-faint"
      >
        <CheckSquare size={15} strokeWidth={1.75} />
        待办 <span className="tabular-nums">{remaining}</span>
      </button>
      <AnimatePresence>
        {open && (
          <motion.ul
            id="trip-todo-list"
            aria-label="旅行待办"
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            transition={{ duration: 0.2, ease: EASE }}
            className="absolute right-0 z-30 mt-2 w-80 rounded-2xl border border-line bg-paper p-2 shadow-card"
          >
            {todos.map((t) => (
              <li key={t.id}>
                <button
                  onClick={() =>
                    setTodos((prev) =>
                      prev.map((x) => (x.id === t.id ? { ...x, done: !x.done } : x)),
                    )
                  }
                  className="flex w-full items-start gap-2.5 rounded-lg px-3 py-2.5 text-left transition-colors hover:bg-paper-dim"
                >
                  {t.done ? (
                    <CheckSquare size={16} strokeWidth={1.75} className="mt-0.5 shrink-0 text-ok" />
                  ) : (
                    <Square size={16} strokeWidth={1.75} className="mt-0.5 shrink-0 text-ink-faint" />
                  )}
                  <span
                    className={`text-[13px] leading-[1.7] ${
                      t.done ? "text-ink-faint line-through" : "text-ink-soft"
                    }`}
                  >
                    {t.text}
                  </span>
                </button>
              </li>
            ))}
          </motion.ul>
        )}
      </AnimatePresence>
    </div>
  );
}
