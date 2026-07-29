"use client";

import { useCallback, useState } from "react";
import Link from "next/link";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { motion, useReducedMotion } from "framer-motion";
import {
  ArrowLeft,
  BookOpenCheck,
  Check,
  LoaderCircle,
  RefreshCw,
} from "lucide-react";
import AvatarEditor from "@/components/avatar/AvatarEditor";
import { ErrorState, LoadingState } from "@/components/data/DataState";
import { getApiError } from "@/lib/request";
import {
  readinessApi,
  readinessQueryKey,
  type AnchorMutationInput,
  type TaskMutationInput,
} from "@/lib/readiness-api";
import type {
  BookingAnchor,
  ReadinessTask,
  TripReadiness,
} from "@/lib/readiness-types";
import AnchorBoard, { type AnchorFormDraft } from "./AnchorBoard";
import ConstraintsPanel, {
  type PersonalConstraintDraft,
} from "./ConstraintsPanel";
import DestinationPanel from "./DestinationPanel";
import { MemberFace } from "./PreparePrimitives";
import ReadinessRail from "./ReadinessRail";
import TaskBoard, { type TaskFormDraft } from "./TaskBoard";

export default function PrepareView({ code }: { code: string }) {
  const normalizedCode = code.toUpperCase();
  const reduce = useReducedMotion();
  const queryClient = useQueryClient();
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [calendarBusy, setCalendarBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [deletedTaskId, setDeletedTaskId] = useState<string | null>(null);
  const query = useQuery({
    queryKey: readinessQueryKey(normalizedCode),
    queryFn: () => readinessApi.get(normalizedCode),
    enabled: Boolean(normalizedCode),
  });

  const refresh = useCallback(async () => {
    await query.refetch();
  }, [query]);

  const perform = useCallback(
    async (
      key: string,
      action: () => Promise<unknown>,
      successMessage: string,
    ) => {
      setBusyKey(key);
      setNotice(null);
      setActionError(null);
      setDeletedTaskId(null);
      try {
        await action();
        setNotice(successMessage);
        await queryClient.invalidateQueries({
          queryKey: readinessQueryKey(normalizedCode),
        });
      } catch (error) {
        const message = getApiError(error);
        setActionError(message);
        await queryClient.invalidateQueries({
          queryKey: readinessQueryKey(normalizedCode),
        });
        throw new Error(message);
      } finally {
        setBusyKey(null);
      }
    },
    [normalizedCode, queryClient],
  );

  if (query.isPending) {
    return (
      <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[1200px] px-5 py-10 md:px-8">
        <LoadingState label="正在翻开出发前手册…" />
      </main>
    );
  }

  if (query.error || !query.data) {
    return (
      <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          title="准备清单暂时没有翻开"
          message={getApiError(query.error)}
          onRetry={() => void refresh()}
        />
      </main>
    );
  }

  const readiness = query.data;
  const currentMember = readiness.members.find((member) => member.isCurrent);
  const partner = readiness.members.find((member) => !member.isCurrent);
  const busy = busyKey !== null;

  if (!currentMember) {
    return (
      <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[900px] px-5 py-20 md:px-8">
        <ErrorState
          title="还不能编辑这份准备清单"
          message="当前会话不是这间旅行房的成员，请从房间邀请链接重新进入。"
          onRetry={() => void refresh()}
        />
      </main>
    );
  }

  const updateCachedAvatar = (avatarUrl: string | null) => {
    queryClient.setQueryData<TripReadiness>(
      readinessQueryKey(normalizedCode),
      (current) =>
        current
          ? {
              ...current,
              members: current.members.map((member) =>
                member.isCurrent ? { ...member, avatarUrl } : member,
              ),
            }
          : current,
    );
  };

  const downloadCalendar = async () => {
    setCalendarBusy(true);
    setActionError(null);
    try {
      const blob = await readinessApi.downloadCalendar(normalizedCode);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `${normalizedCode}-出发准备.ics`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
      setNotice("日历文件已导出，可以加入手机或电脑日历。");
    } catch (error) {
      setActionError(getApiError(error));
    } finally {
      setCalendarBusy(false);
    }
  };

  return (
    <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[1380px] px-5 pb-24 md:px-8">
      <motion.header
        initial={reduce ? false : { opacity: 0, y: 14 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: [0.16, 1, 0.3, 1] }}
        className="border-b border-line py-8 sm:py-10"
      >
        <div className="flex flex-col gap-7 lg:flex-row lg:items-end lg:justify-between">
          <div>
            <Link
              href={`/room/${normalizedCode}`}
              className="inline-flex items-center gap-1.5 text-[11px] text-ink-faint hover:text-ink"
            >
              <ArrowLeft size={13} />
              返回旅行房间
            </Link>
            <p className="mt-6 flex items-center gap-2 text-[10px] tracking-[0.22em] text-seal">
              <BookOpenCheck size={13} />
              TRIP PREPARATION · {normalizedCode}
            </p>
            <h1 className="mt-3 font-serif text-[34px] leading-[1.1] tracking-wide sm:text-[46px]">
              出发前，把重要的事
              <br className="hidden sm:block" />
              一笔一笔写清楚。
            </h1>
            <p className="mt-4 max-w-2xl text-[13px] leading-7 text-ink-soft">
              共同确认目的地，各自写下边界，再把真实预订钉进时间线。AI
              只读取你们明确确认过的锚点。
            </p>
          </div>

          <div className="flex items-center gap-4 rounded-2xl border border-line bg-paper px-4 py-3 shadow-card">
            <AvatarEditor
              code={normalizedCode}
              member={currentMember}
              onUploaded={updateCachedAvatar}
            />
            <div className="min-w-0">
              <p className="truncate text-[12px] font-[630]">
                {currentMember.displayName}
                <span className="ml-1.5 font-normal text-ink-faint">你</span>
              </p>
              <p className="mt-1 text-[10px] text-ink-faint">
                点击头像可更换 · 旧头像会保留到上传成功
              </p>
            </div>
            {partner && (
              <>
                <span className="h-8 w-px bg-line" />
                <MemberFace member={partner} />
              </>
            )}
          </div>
        </div>
      </motion.header>

      {(notice || actionError) && (
        <div
          role={actionError ? "alert" : "status"}
          className={`mt-5 flex items-start justify-between gap-4 rounded-xl border px-4 py-3 text-[12px] leading-6 ${
            actionError
              ? "border-seal/20 bg-seal/[0.04] text-seal"
              : "border-ok/20 bg-ok/[0.04] text-ok"
          }`}
        >
          <span className="inline-flex items-center gap-2">
            {busy ? (
              <LoaderCircle size={13} className="animate-spin" />
            ) : actionError ? (
              <RefreshCw size={13} />
            ) : (
              <Check size={13} />
            )}
            {actionError ?? notice}
          </span>
          {actionError ? (
            <button
              type="button"
              onClick={() => void refresh()}
              className="shrink-0 underline underline-offset-4"
            >
              刷新重试
            </button>
          ) : deletedTaskId ? (
            <button
              type="button"
              disabled={Boolean(busyKey)}
              onClick={() =>
                void perform(
                  `restore-task-${deletedTaskId}`,
                  () =>
                    readinessApi.restoreTask(normalizedCode, deletedTaskId, {
                      expectedRevision:
                        query.data?.revision ?? readiness.revision,
                    }),
                  "待办已恢复。",
                ).catch(() => undefined)
              }
              className="shrink-0 underline underline-offset-4 disabled:opacity-40"
            >
              撤销删除
            </button>
          ) : null}
        </div>
      )}

      <div className="mt-8 grid gap-7 lg:grid-cols-[minmax(0,1fr)_320px]">
        <motion.div
          initial={reduce ? false : "hidden"}
          animate="visible"
          variants={{
            hidden: {},
            visible: { transition: { staggerChildren: 0.07 } },
          }}
          className="min-w-0 space-y-7"
        >
          <Reveal reduce={Boolean(reduce)}>
            <DestinationPanel
              destination={readiness.destination}
              members={readiness.members}
              busy={busyKey === "destination"}
              onConfirm={() =>
                perform(
                  "destination",
                  () =>
                    readinessApi.chooseDestination(normalizedCode, {
                      cityId: readiness.destination.cityId!,
                      matchRound: readiness.destination.matchRound,
                      matchFingerprint:
                        readiness.destination.matchFingerprint,
                      confirmed: true,
                      expectedRevision: readiness.revision,
                    }),
                  "你的目的地确认已经提交。",
                ).catch(() => undefined)
              }
            />
          </Reveal>

          <Reveal reduce={Boolean(reduce)}>
            <ConstraintsPanel
              members={readiness.members}
              constraints={readiness.constraints}
              busy={busyKey === "constraints"}
              onSave={(input) =>
                perform(
                  "constraints",
                  () =>
                    readinessApi.updateMyConstraints(normalizedCode, {
                      ...input,
                      expectedRevision: readiness.revision,
                    }),
                  "你的个人约束已更新。",
                )
              }
            />
          </Reveal>

          <Reveal reduce={Boolean(reduce)}>
            <AnchorBoard
              anchors={readiness.anchors}
              members={readiness.members}
              busy={busy}
              onPrefill={(orderText) =>
                readinessApi.prefillAnchor(normalizedCode, orderText)
              }
              onCreate={(input) =>
                perform(
                  "anchor-create",
                  () =>
                    readinessApi.createAnchor(normalizedCode, {
                      ...input,
                      expectedRevision: readiness.revision,
                    }),
                  "时间锚点已保存。",
                )
              }
              onConfirm={(anchor) =>
                perform(
                  `anchor-${anchor.id}`,
                  () =>
                    readinessApi.updateAnchor(
                      normalizedCode,
                      anchor.id,
                      toAnchorMutation(anchor, readiness.revision, "CONFIRMED"),
                    ),
                  "锚点已确认，后续 AI 行程可以读取它。",
                ).catch(() => undefined)
              }
              onDelete={(anchor) =>
                perform(
                  `anchor-${anchor.id}`,
                  () =>
                    readinessApi.deleteAnchor(normalizedCode, anchor.id, {
                      expectedRevision: readiness.revision,
                      expectedVersion: anchor.version,
                    }),
                  "时间锚点已移除。",
                ).catch(() => undefined)
              }
            />
          </Reveal>

          <Reveal reduce={Boolean(reduce)}>
            <TaskBoard
              tasks={readiness.tasks}
              members={readiness.members}
              busy={busy}
              onCreate={(input) =>
                perform(
                  "task-create",
                  () =>
                    readinessApi.createTask(normalizedCode, {
                      ...input,
                      expectedRevision: readiness.revision,
                    }),
                  "待办已添加。",
                )
              }
              onUpdate={(task, input) =>
                perform(
                  `task-${task.id}`,
                  () =>
                    readinessApi.updateTask(
                      normalizedCode,
                      task.id,
                      toTaskMutation(input, readiness.revision, task.version),
                    ),
                  "待办状态已更新。",
                ).catch(() => undefined)
              }
              onDelete={(task) =>
                perform(
                  `task-${task.id}`,
                  () =>
                    readinessApi
                      .deleteTask(normalizedCode, task.id, {
                        expectedRevision: readiness.revision,
                        expectedVersion: task.version,
                      })
                      .then((snapshot) => {
                        setDeletedTaskId(task.id);
                        return snapshot;
                      }),
                  "待办已删除。",
                ).catch(() => undefined)
              }
            />
          </Reveal>
        </motion.div>

        <ReadinessRail
          readiness={readiness}
          busy={busy}
          calendarBusy={calendarBusy}
          onCalendar={downloadCalendar}
          onApproveItinerary={() => {
            const approval = readiness.itineraryApproval;
            if (!approval) return Promise.resolve();
            return perform(
              "itinerary-approval",
              () =>
                readinessApi.approveItinerary(
                  normalizedCode,
                  approval.draftId,
                  {
                    approved: true,
                    expectedRevision: readiness.revision,
                    draftVersion: approval.draftVersion,
                    planningFactsHash: approval.planningFactsHash,
                  },
                ),
              "你的新版行程确认已经提交。",
            ).catch(() => undefined);
          }}
        />
      </div>
    </main>
  );
}

function Reveal({
  children,
  reduce,
}: {
  children: React.ReactNode;
  reduce: boolean;
}) {
  return (
    <motion.div
      variants={
        reduce
          ? undefined
          : {
              hidden: { opacity: 0, y: 14 },
              visible: { opacity: 1, y: 0 },
            }
      }
      transition={{ duration: 0.4, ease: [0.16, 1, 0.3, 1] }}
    >
      {children}
    </motion.div>
  );
}

function toAnchorMutation(
  anchor: BookingAnchor,
  expectedRevision: number,
  status: AnchorMutationInput["status"],
): AnchorMutationInput {
  return {
    kind: anchor.kind,
    title: anchor.title,
    startsAt: anchor.startsAt,
    endsAt: anchor.endsAt,
    location: anchor.location,
    reference: anchor.reference,
    remindAt: anchor.remindAt,
    notes: anchor.notes,
    details: anchor.details,
    status,
    expectedRevision,
    expectedVersion: anchor.version,
  };
}

function toTaskMutation(
  input: TaskFormDraft,
  expectedRevision: number,
  expectedVersion: number,
): TaskMutationInput {
  return {
    ...input,
    expectedRevision,
    expectedVersion,
  };
}
