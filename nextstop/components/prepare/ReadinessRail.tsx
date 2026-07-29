"use client";

import {
  AlertTriangle,
  CalendarPlus,
  Check,
  Clock3,
  FileCheck2,
  LoaderCircle,
  ShieldCheck,
} from "lucide-react";
import type { TripReadiness } from "@/lib/readiness-types";
import { deriveReadinessSummary } from "@/lib/readiness-types";
import { ConfirmationPair } from "./PreparePrimitives";

export default function ReadinessRail({
  readiness,
  busy,
  calendarBusy,
  onCalendar,
  onApproveItinerary,
}: {
  readiness: TripReadiness;
  busy: boolean;
  calendarBusy: boolean;
  onCalendar: () => Promise<void>;
  onApproveItinerary: () => Promise<void>;
}) {
  const summary = deriveReadinessSummary(readiness);
  const reminders = collectReminders(readiness);
  const approval = readiness.itineraryApproval;
  const current = readiness.members.find((member) => member.isCurrent);
  const currentApproved = approval?.confirmations.some(
    (confirmation) =>
      confirmation.memberId === current?.id &&
      confirmation.status === "CONFIRMED",
  );

  return (
    <aside className="space-y-5 self-start lg:sticky lg:top-24">
      <section className="overflow-hidden rounded-[22px] bg-dai-deep text-paper shadow-card">
        <div className="border-b border-paper/10 p-6">
          <p className="text-[10px] tracking-[0.2em] text-paper/45">
            DEPARTURE READINESS
          </p>
          <div className="mt-4 flex items-end justify-between gap-4">
            <div>
              <p className="font-serif text-4xl tabular-nums">{summary.score}%</p>
              <p className="mt-1 text-[11px] text-paper/45">
                {summary.completedSteps}/{summary.totalSteps} 项准备完成
              </p>
            </div>
            <span className="seal-stamp h-16 w-16 border-paper/35 text-[10px] text-paper">
              出发
              <br />
              手册
            </span>
          </div>
          <div className="mt-5 h-1.5 overflow-hidden rounded-full bg-paper/10">
            <div
              className="h-full rounded-full bg-seal transition-[width] duration-500"
              style={{ width: `${summary.score}%` }}
            />
          </div>
        </div>
        <dl className="grid grid-cols-3 divide-x divide-paper/10 px-2 py-5 text-center">
          <div>
            <dt className="text-[9px] tracking-wider text-paper/35">待办</dt>
            <dd className="mt-1 text-lg tabular-nums">{summary.pendingTasks}</dd>
          </div>
          <div>
            <dt className="text-[9px] tracking-wider text-paper/35">临近锚点</dt>
            <dd className="mt-1 text-lg tabular-nums">
              {summary.upcomingAnchors}
            </dd>
          </div>
          <div>
            <dt className="text-[9px] tracking-wider text-paper/35">目的地</dt>
            <dd className="mt-1 text-[11px]">
              {summary.destinationReady ? "已确认" : "待盖章"}
            </dd>
          </div>
        </dl>
      </section>

      <section className="rounded-[22px] border border-line bg-paper p-5 shadow-card">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-[10px] tracking-[0.18em] text-seal">NEXT UP</p>
            <h2 className="mt-2 font-serif text-lg">临期提醒</h2>
          </div>
          <Clock3 size={17} className="text-ink-faint" />
        </div>
        {reminders.length > 0 ? (
          <ul className="mt-4 space-y-3">
            {reminders.slice(0, 4).map((reminder) => (
              <li
                key={reminder.id}
                className="border-l-2 border-seal/35 pl-3"
              >
                <p className="text-[11px] font-[630]">{reminder.title}</p>
                <p className="mt-1 text-[10px] text-ink-faint">
                  {formatDateTime(reminder.at)}
                </p>
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-4 text-[11px] leading-5 text-ink-faint">
            暂无未来七天内的提醒。新增锚点或任务截止时间后会自动汇总。
          </p>
        )}
      </section>

      <section className="rounded-[22px] border border-line bg-paper p-5 shadow-card">
        <p className="text-[10px] tracking-[0.18em] text-seal">CALENDAR</p>
        <h2 className="mt-2 font-serif text-lg">带走这份时间表</h2>
        <p className="mt-2 text-[11px] leading-5 text-ink-faint">
          导出已确认锚点和未完成任务，可加入系统日历继续接收提醒。
        </p>
        <button
          type="button"
          onClick={() => void onCalendar()}
          disabled={calendarBusy}
          className="mt-4 inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full border border-dai/20 text-[12px] text-dai hover:bg-dai/[0.035] disabled:opacity-45"
        >
          {calendarBusy ? (
            <LoaderCircle size={14} className="animate-spin" />
          ) : (
            <CalendarPlus size={14} />
          )}
          {calendarBusy ? "正在整理…" : "导出日历 (.ics)"}
        </button>
      </section>

      <section className="rounded-[22px] border border-line bg-paper p-5 shadow-card">
        <div className="flex items-start gap-3">
          <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-ok/[0.08] text-ok">
            {approval?.stale ? (
              <AlertTriangle size={16} />
            ) : (
              <FileCheck2 size={16} />
            )}
          </span>
          <div>
            <p className="text-[10px] tracking-[0.18em] text-seal">
              ITINERARY APPROVAL
            </p>
            <h2 className="mt-2 font-serif text-lg">新版正式行程</h2>
          </div>
        </div>
        {approval ? (
          <>
            <p className="mt-4 text-[11px] leading-5 text-ink-soft">
              {approval.stale
                ? "准备事实已变化，这版行程需要重新生成后再确认。"
                : approval.approved
                  ? "双方已经确认，这版已成为正式行程。"
                  : approval.draftTitle || "有一份新版草稿等待双方确认。"}
            </p>
            <div className="mt-4">
              <ConfirmationPair
                members={readiness.members}
                confirmations={approval.confirmations}
              />
            </div>
            {!approval.approved && !approval.stale && (
              <button
                type="button"
                onClick={() => void onApproveItinerary()}
                disabled={busy || currentApproved}
                className="mt-4 inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full bg-seal text-[12px] text-paper disabled:opacity-45"
              >
                {currentApproved ? <Check size={14} /> : <ShieldCheck size={14} />}
                {currentApproved ? "我的确认已提交" : "确认采用这版"}
              </button>
            )}
          </>
        ) : (
          <p className="mt-4 text-[11px] leading-5 text-ink-faint">
            暂无待确认草稿。生成新版后会在这里让双方分别确认。
          </p>
        )}
      </section>
    </aside>
  );
}

interface Reminder {
  id: string;
  title: string;
  at: string;
}

function collectReminders(readiness: TripReadiness): Reminder[] {
  const now = Date.now();
  const inSevenDays = now + 7 * 24 * 60 * 60 * 1_000;
  const anchors = readiness.anchors.flatMap((anchor): Reminder[] => {
    if (anchor.status === "CANCELLED") return [];
    const at = anchor.remindAt ?? anchor.startsAt;
    const time = at ? new Date(at).getTime() : Number.NaN;
    return Number.isFinite(time) && time >= now && time <= inSevenDays
      ? [{ id: `anchor-${anchor.id}`, title: anchor.title, at: at! }]
      : [];
  });
  const tasks = readiness.tasks.flatMap((task): Reminder[] => {
    if (task.status === "DONE" || task.status === "WAIVED" || !task.dueAt) {
      return [];
    }
    const time = new Date(task.dueAt).getTime();
    return Number.isFinite(time) && time >= now && time <= inSevenDays
      ? [{ id: `task-${task.id}`, title: task.title, at: task.dueAt }]
      : [];
  });
  return [...anchors, ...tasks].sort(
    (left, right) =>
      new Date(left.at).getTime() - new Date(right.at).getTime(),
  );
}

function formatDateTime(value: string) {
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return value;
  return new Intl.DateTimeFormat("zh-CN", {
    month: "numeric",
    day: "numeric",
    weekday: "short",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}
