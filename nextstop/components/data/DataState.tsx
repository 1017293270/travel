"use client";

import { AlertTriangle, DatabaseZap, RefreshCw } from "lucide-react";
import type { ReactNode } from "react";

export function LoadingState({
  label = "正在铺开最新地图…",
}: {
  label?: string;
}) {
  return (
    <div className="grid gap-4 py-10" aria-live="polite" aria-busy="true">
      <div className="h-28 animate-pulse rounded-2xl bg-paper-dim" />
      <div className="h-28 animate-pulse rounded-2xl bg-paper-dim/70" />
      <p className="text-center text-[13px] text-ink-faint">{label}</p>
    </div>
  );
}

export function ErrorState({
  title = "这部分地图暂时没有铺开",
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="rounded-2xl border border-seal/20 bg-seal/[0.035] px-6 py-10 text-center">
      <AlertTriangle className="mx-auto text-seal" size={24} strokeWidth={1.5} />
      <h2 className="mt-4 font-serif text-xl">{title}</h2>
      <p className="mx-auto mt-2 max-w-lg text-[13px] leading-7 text-ink-soft">
        {message}
      </p>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="mt-5 inline-flex items-center gap-2 rounded-full border border-line bg-paper px-5 py-2 text-[13px] text-ink transition-colors hover:border-ink-faint"
        >
          <RefreshCw size={14} strokeWidth={1.75} />
          重新加载
        </button>
      )}
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <div className="rounded-2xl border border-dashed border-line bg-paper-dim/30 px-6 py-12 text-center">
      <DatabaseZap className="mx-auto text-ink-faint" size={24} strokeWidth={1.5} />
      <h2 className="mt-4 font-serif text-xl">{title}</h2>
      <p className="mx-auto mt-2 max-w-lg text-[13px] leading-7 text-ink-faint">
        {description}
      </p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}
