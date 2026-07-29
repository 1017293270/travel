"use client";

import { useMemo, useState } from "react";
import {
  CheckCircle2,
  Circle,
  CircleDashed,
  LoaderCircle,
  Plus,
  Trash2,
  UserRound,
} from "lucide-react";
import type {
  ReadinessMember,
  ReadinessTask,
  ReadinessTaskStatus,
} from "@/lib/readiness-types";
import {
  inputClass,
  MemberFace,
  PaperPanel,
  SectionHeading,
} from "./PreparePrimitives";

export interface TaskFormDraft {
  title: string;
  status: ReadinessTaskStatus;
  assigneeMemberId?: string | null;
  dueAt?: string | null;
  anchorId?: string | null;
}

export default function TaskBoard({
  tasks,
  members,
  busy,
  onCreate,
  onUpdate,
  onDelete,
}: {
  tasks: ReadinessTask[];
  members: ReadinessMember[];
  busy: boolean;
  onCreate: (input: TaskFormDraft) => Promise<void>;
  onUpdate: (
    task: ReadinessTask,
    input: TaskFormDraft,
  ) => Promise<void>;
  onDelete: (task: ReadinessTask) => Promise<void>;
}) {
  const [title, setTitle] = useState("");
  const [assignee, setAssignee] = useState<string>("");
  const [dueAt, setDueAt] = useState("");
  const [localBusy, setLocalBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const ordered = useMemo(
    () => [...tasks].sort((a, b) => a.position - b.position),
    [tasks],
  );
  const resolved = tasks.filter(
    (task) => task.status === "DONE" || task.status === "WAIVED",
  ).length;

  const create = async () => {
    if (!title.trim()) {
      setError("先写下要准备的事情。");
      return;
    }
    setLocalBusy(true);
    setError(null);
    try {
      await onCreate({
        title: title.trim(),
        status: "OPEN",
        assigneeMemberId: assignee || null,
        dueAt: toIso(dueAt),
      });
      setTitle("");
      setDueAt("");
    } catch (createError) {
      setError(
        createError instanceof Error ? createError.message : "新增任务失败。",
      );
    } finally {
      setLocalBusy(false);
    }
  };

  return (
    <PaperPanel>
      <SectionHeading
        eyebrow="SHARED TASKS"
        title="出发待办"
        description="两个人都能编辑、认领和完成。任务不会混进 AI 行程的事实输入。"
        action={
          <span className="text-[11px] text-ink-faint tabular-nums">
            {resolved}/{tasks.length || 0} 已处理
          </span>
        }
      />
      <div className="p-5 sm:p-7">
        <div className="grid gap-3 rounded-2xl bg-paper-dim/55 p-4 lg:grid-cols-[minmax(180px,1fr)_160px_190px_auto] lg:items-end">
          <label className="block">
            <span className="mb-2 block text-[11px] text-ink-faint">新任务</span>
            <input
              value={title}
              onChange={(event) => setTitle(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === "Enter") void create();
              }}
              placeholder="例如：下载离线地图"
              className={inputClass}
            />
          </label>
          <label className="block">
            <span className="mb-2 block text-[11px] text-ink-faint">负责人</span>
            <select
              value={assignee}
              onChange={(event) => setAssignee(event.target.value)}
              className={inputClass}
            >
              <option value="">暂不指派</option>
              {members.map((member) => (
                <option key={member.id} value={member.id}>
                  {member.displayName}
                  {member.isCurrent ? "（你）" : ""}
                </option>
              ))}
            </select>
          </label>
          <label className="block">
            <span className="mb-2 block text-[11px] text-ink-faint">截止时间</span>
            <input
              type="datetime-local"
              value={dueAt}
              onChange={(event) => setDueAt(event.target.value)}
              className={inputClass}
            />
          </label>
          <button
            type="button"
            onClick={() => void create()}
            disabled={busy || localBusy}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-full bg-seal px-5 py-3 text-[12px] text-paper disabled:opacity-45"
          >
            {localBusy ? (
              <LoaderCircle size={14} className="animate-spin" />
            ) : (
              <Plus size={14} />
            )}
            添加
          </button>
        </div>
        {error && (
          <p className="mt-3 text-[11px] text-seal" role="alert">
            {error}
          </p>
        )}

        {ordered.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-dashed border-line px-6 py-9 text-center">
            <CircleDashed size={21} className="mx-auto text-ink-faint" />
            <p className="mt-3 font-serif text-lg">暂时没有待办</p>
            <p className="mt-2 text-[11px] leading-5 text-ink-faint">
              把订票、证件、行李和付款拆成几件明确的小事。
            </p>
          </div>
        ) : (
          <ul className="mt-6 divide-y divide-line">
            {ordered.map((task) => (
              <TaskRow
                key={task.id}
                task={task}
                members={members}
                busy={busy}
                onUpdate={onUpdate}
                onDelete={onDelete}
              />
            ))}
          </ul>
        )}
      </div>
    </PaperPanel>
  );
}

function TaskRow({
  task,
  members,
  busy,
  onUpdate,
  onDelete,
}: {
  task: ReadinessTask;
  members: ReadinessMember[];
  busy: boolean;
  onUpdate: (
    task: ReadinessTask,
    input: TaskFormDraft,
  ) => Promise<void>;
  onDelete: (task: ReadinessTask) => Promise<void>;
}) {
  const assignee = members.find(
    (member) => member.id === task.assigneeMemberId,
  );
  const resolved = task.status === "DONE" || task.status === "WAIVED";
  const toggle = () =>
    onUpdate(task, {
      title: task.title,
      status: resolved ? "OPEN" : "DONE",
      assigneeMemberId: task.assigneeMemberId,
      dueAt: task.dueAt,
      anchorId: task.anchorId,
    });

  return (
    <li className="grid gap-3 py-4 sm:grid-cols-[auto_minmax(0,1fr)_auto] sm:items-center">
      <button
        type="button"
        onClick={() => void toggle()}
        disabled={busy}
        aria-label={resolved ? `重新打开${task.title}` : `完成${task.title}`}
        className={`rounded-full p-2 ${
          resolved ? "text-ok" : "text-ink-faint hover:text-dai"
        } disabled:opacity-40`}
      >
        {resolved ? <CheckCircle2 size={19} /> : <Circle size={19} />}
      </button>
      <div className="min-w-0">
        <p
          className={`truncate text-[13px] ${
            resolved ? "text-ink-faint line-through" : "text-ink"
          }`}
        >
          {task.title}
        </p>
        <div className="mt-1 flex flex-wrap items-center gap-3 text-[10px] text-ink-faint">
          {assignee ? (
            <span className="inline-flex items-center gap-1.5">
              <MemberFace member={assignee} size="sm" />
              {assignee.displayName}
            </span>
          ) : (
            <span className="inline-flex items-center gap-1">
              <UserRound size={11} />
              待认领
            </span>
          )}
          {task.dueAt && <span>截止 {formatDateTime(task.dueAt)}</span>}
        </div>
      </div>
      <div className="flex items-center gap-1">
        <select
          value={task.status}
          onChange={(event) =>
            void onUpdate(task, {
              title: task.title,
              status: event.target.value as ReadinessTaskStatus,
              assigneeMemberId: task.assigneeMemberId,
              dueAt: task.dueAt,
              anchorId: task.anchorId,
            })
          }
          disabled={busy}
          aria-label={`${task.title}的状态`}
          className="rounded-full border border-line bg-paper px-3 py-2 text-[10px] text-ink-soft outline-none disabled:opacity-40"
        >
          <option value="OPEN">待开始</option>
          <option value="IN_PROGRESS">进行中</option>
          <option value="DONE">已完成</option>
          <option value="WAIVED">不再需要</option>
        </select>
        <button
          type="button"
          onClick={() => {
            if (window.confirm(`确定删除“${task.title}”吗？`)) {
              void onDelete(task);
            }
          }}
          disabled={busy}
          aria-label={`删除${task.title}`}
          className="rounded-full p-2.5 text-ink-faint hover:bg-seal/[0.05] hover:text-seal disabled:opacity-40"
        >
          <Trash2 size={14} />
        </button>
      </div>
    </li>
  );
}

function toIso(value?: string | null) {
  if (!value) return null;
  const date = new Date(value);
  return Number.isFinite(date.getTime()) ? date.toISOString() : value;
}

function formatDateTime(value: string) {
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return value;
  return new Intl.DateTimeFormat("zh-CN", {
    month: "numeric",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}
