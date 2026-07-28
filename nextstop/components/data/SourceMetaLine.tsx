import { Clock3, ExternalLink, ShieldCheck, TriangleAlert } from "lucide-react";
import type { SourceMeta } from "@/lib/api-types";

const relative = new Intl.RelativeTimeFormat("zh-CN", { numeric: "auto" });

function formatFreshness(value?: string | null) {
  if (!value) return "更新时间未知";
  const timestamp = new Date(value).getTime();
  if (!Number.isFinite(timestamp)) return "更新时间未知";
  const minutes = Math.round((timestamp - Date.now()) / 60_000);
  if (Math.abs(minutes) < 60) return relative.format(minutes, "minute");
  const hours = Math.round(minutes / 60);
  if (Math.abs(hours) < 24) return relative.format(hours, "hour");
  return new Intl.DateTimeFormat("zh-CN", {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(timestamp);
}

export default function SourceMetaLine({
  meta,
  compact = false,
}: {
  meta: SourceMeta;
  compact?: boolean;
}) {
  const stale =
    meta.stale ??
    (meta.expiresAt ? new Date(meta.expiresAt).getTime() < Date.now() : false);

  return (
    <div
      className={`flex flex-wrap items-center gap-x-3 gap-y-1 ${
        compact ? "text-[11px]" : "text-[12px]"
      } text-ink-faint`}
    >
      <span className="inline-flex items-center gap-1.5">
        {stale ? (
          <TriangleAlert size={13} className="text-seal" />
        ) : (
          <ShieldCheck size={13} className="text-ok" />
        )}
        {stale ? "缓存已过期，正在更新" : meta.source ? `来源：${meta.source}` : "来源待核验"}
      </span>
      <span className="inline-flex items-center gap-1.5">
        <Clock3 size={13} />
        {formatFreshness(meta.fetchedAt)}
      </span>
      {typeof meta.confidence === "number" && (
        <span>可信度 {Math.round(meta.confidence * (meta.confidence <= 1 ? 100 : 1))}%</span>
      )}
      {meta.sourceUrl && (
        <a
          href={meta.sourceUrl}
          target="_blank"
          rel="noreferrer"
          className="inline-flex items-center gap-1 text-dai underline-offset-4 hover:underline"
        >
          查看来源
          <ExternalLink size={11} />
        </a>
      )}
    </div>
  );
}
