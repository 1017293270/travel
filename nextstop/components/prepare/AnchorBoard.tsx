"use client";

import { useState } from "react";
import {
  AlertTriangle,
  CalendarClock,
  Check,
  ClipboardPaste,
  Clock3,
  Hotel,
  LoaderCircle,
  MapPin,
  Plus,
  Sparkles,
  TicketCheck,
  TrainFront,
  Trash2,
  X,
} from "lucide-react";
import { getApiError } from "@/lib/request";
import type {
  AnchorPrefillTicket,
  BookingAnchor,
  BookingAnchorInput,
  BookingAnchorKind,
  BookingAnchorStatus,
  ReadinessMember,
} from "@/lib/readiness-types";
import {
  sortBookingAnchors,
} from "@/lib/readiness-types";
import {
  FieldLabel,
  inputClass,
  MemberFace,
  PaperPanel,
  SectionHeading,
} from "./PreparePrimitives";

export interface AnchorFormDraft extends BookingAnchorInput {
  status: BookingAnchorStatus;
  prefillTicketId?: string;
  prefillProof?: string;
}

const EMPTY_ANCHOR: AnchorFormDraft = {
  kind: "TRANSPORT",
  title: "",
  startsAt: null,
  endsAt: null,
  location: null,
  reference: null,
  remindAt: null,
  notes: null,
  details: {},
  status: "PLANNED",
};

export default function AnchorBoard({
  anchors,
  members,
  busy,
  onPrefill,
  onCreate,
  onConfirm,
  onDelete,
}: {
  anchors: BookingAnchor[];
  members: ReadinessMember[];
  busy: boolean;
  onPrefill: (orderText: string) => Promise<AnchorPrefillTicket>;
  onCreate: (input: AnchorFormDraft) => Promise<void>;
  onConfirm: (anchor: BookingAnchor) => Promise<void>;
  onDelete: (anchor: BookingAnchor) => Promise<void>;
}) {
  const [composerOpen, setComposerOpen] = useState(false);
  const [mode, setMode] = useState<"MANUAL" | "PASTE">("MANUAL");
  const [draft, setDraft] = useState<AnchorFormDraft>(EMPTY_ANCHOR);
  const [orderText, setOrderText] = useState("");
  const [prefill, setPrefill] = useState<AnchorPrefillTicket | null>(null);
  const [localBusy, setLocalBusy] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);
  const sorted = sortBookingAnchors(anchors);

  const runPrefill = async () => {
    if (orderText.trim().length < 8) {
      setLocalError("请粘贴完整一些的订单文字，至少包含行程或预订信息。");
      return;
    }
    setLocalBusy(true);
    setLocalError(null);
    try {
      const ticket = await onPrefill(orderText.trim());
      setPrefill(ticket);
      if (ticket.status === "READY" && ticket.input) {
        setDraft({
          ...EMPTY_ANCHOR,
          ...ticket.input,
          startsAt: toLocalDateTime(ticket.input.startsAt),
          endsAt: toLocalDateTime(ticket.input.endsAt),
          remindAt: toLocalDateTime(ticket.input.remindAt),
          status: "PLANNED",
          prefillTicketId: ticket.id,
          prefillProof: ticket.proof ?? undefined,
        });
      }
    } catch (error) {
      setLocalError(getApiError(error));
    } finally {
      setLocalBusy(false);
    }
  };

  const submit = async () => {
    if (!draft.title.trim()) {
      setLocalError("请写下这项预订的名称。");
      return;
    }
    setLocalBusy(true);
    setLocalError(null);
    try {
      await onCreate({
        ...draft,
        title: draft.title.trim(),
        startsAt: toIso(draft.startsAt),
        endsAt: toIso(draft.endsAt),
        remindAt: toIso(draft.remindAt),
      });
      setDraft(EMPTY_ANCHOR);
      setOrderText("");
      setPrefill(null);
      setComposerOpen(false);
    } catch (error) {
      setLocalError(error instanceof Error ? error.message : "保存失败，请重试。");
    } finally {
      setLocalBusy(false);
    }
  };

  return (
    <PaperPanel>
      <SectionHeading
        eyebrow="BOOKING ANCHORS"
        title="时间锚点"
        description="车票、住宿和预约先钉在时间线上。只有“已确认”的锚点会进入 AI 行程输入。"
        action={
          <button
            type="button"
            onClick={() => setComposerOpen((current) => !current)}
            className="inline-flex min-h-10 items-center gap-2 rounded-full bg-dai px-4 py-2.5 text-[12px] text-paper"
          >
            {composerOpen ? <X size={14} /> : <Plus size={14} />}
            {composerOpen ? "收起" : "添加锚点"}
          </button>
        }
      />

      {composerOpen && (
        <div className="border-b border-line bg-paper-dim/30 p-5 sm:p-7">
          <div className="flex w-fit rounded-full border border-line bg-paper p-1">
            <ModeButton
              active={mode === "MANUAL"}
              onClick={() => setMode("MANUAL")}
            >
              手动填写
            </ModeButton>
            <ModeButton
              active={mode === "PASTE"}
              onClick={() => setMode("PASTE")}
            >
              <ClipboardPaste size={13} />
              粘贴订单
            </ModeButton>
          </div>

          {mode === "PASTE" && (
            <div className="mt-5 rounded-2xl border border-dai/15 bg-dai/[0.035] p-4 sm:p-5">
              <div className="flex items-start gap-3">
                <Sparkles size={16} className="mt-0.5 shrink-0 text-seal" />
                <div className="min-w-0 flex-1">
                  <p className="text-[12px] font-[630]">让 MiniMax 先抄写字段</p>
                  <p className="mt-1 text-[11px] leading-5 text-ink-faint">
                    原文只用于生成可编辑的预填结果。没有经过你核对，不会保存成时间锚点。
                  </p>
                  <textarea
                    value={orderText}
                    onChange={(event) => setOrderText(event.target.value)}
                    rows={4}
                    placeholder="粘贴航班、火车、酒店或门票订单文字…"
                    className={`${inputClass} mt-3 resize-y`}
                  />
                  <button
                    type="button"
                    onClick={() => void runPrefill()}
                    disabled={localBusy || busy}
                    className="mt-3 inline-flex min-h-10 items-center gap-2 rounded-full border border-dai/20 bg-paper px-4 py-2.5 text-[12px] text-dai disabled:opacity-45"
                  >
                    {localBusy ? (
                      <LoaderCircle size={14} className="animate-spin" />
                    ) : (
                      <Sparkles size={14} />
                    )}
                    {localBusy ? "正在识别…" : "生成可编辑预填"}
                  </button>
                </div>
              </div>
              {prefill?.status === "READY" && (
                <div className="mt-4 rounded-xl bg-ok/[0.06] px-4 py-3 text-[11px] leading-5 text-ok">
                  已完成预填
                  {typeof prefill.confidence === "number" &&
                    ` · 置信度 ${Math.round(prefill.confidence * 100)}%`}
                  。请继续核对下方字段。
                </div>
              )}
              {prefill?.warnings.map((warning) => (
                <p
                  key={warning}
                  className="mt-2 flex items-start gap-2 text-[11px] leading-5 text-seal"
                >
                  <AlertTriangle size={12} className="mt-1 shrink-0" />
                  {warning}
                </p>
              ))}
            </div>
          )}

          {(mode === "MANUAL" || prefill?.status === "READY") && (
            <AnchorForm
              draft={draft}
              onChange={setDraft}
              disabled={localBusy || busy}
              onSubmit={() => void submit()}
            />
          )}

          {localError && (
            <p className="mt-4 text-[12px] leading-6 text-seal" role="alert">
              {localError}
            </p>
          )}
        </div>
      )}

      <div className="p-5 sm:p-7">
        {sorted.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-line bg-paper-dim/25 px-6 py-10 text-center">
            <CalendarClock size={22} className="mx-auto text-ink-faint" />
            <p className="mt-3 font-serif text-lg">时间线上还是一张白纸</p>
            <p className="mx-auto mt-2 max-w-lg text-[12px] leading-6 text-ink-faint">
              可以手填，也可以粘贴订单文字后逐项核对。计划中的项目不会误导 AI。
            </p>
          </div>
        ) : (
          <ol className="space-y-3">
            {sorted.map((anchor) => (
              <AnchorRow
                key={anchor.id}
                anchor={anchor}
                members={members}
                busy={busy}
                onConfirm={onConfirm}
                onDelete={onDelete}
              />
            ))}
          </ol>
        )}
      </div>
    </PaperPanel>
  );
}

function AnchorForm({
  draft,
  onChange,
  disabled,
  onSubmit,
}: {
  draft: AnchorFormDraft;
  onChange: (draft: AnchorFormDraft) => void;
  disabled: boolean;
  onSubmit: () => void;
}) {
  return (
    <div className="mt-5 rounded-2xl border border-line bg-paper p-4 sm:p-5">
      <div className="grid gap-4 sm:grid-cols-2">
        <FieldLabel label="类型">
          <select
            value={draft.kind}
            onChange={(event) =>
              onChange({
                ...draft,
                kind: event.target.value as BookingAnchorKind,
              })
            }
            disabled={disabled}
            className={inputClass}
          >
            <option value="TRANSPORT">交通 · 航班 / 火车</option>
            <option value="LODGING">住宿 · 酒店 / 民宿</option>
            <option value="RESERVATION">预约 · 门票 / 餐厅</option>
            <option value="OTHER">其他固定安排</option>
          </select>
        </FieldLabel>
        <FieldLabel label="确认状态">
          <select
            value={draft.status}
            onChange={(event) =>
              onChange({
                ...draft,
                status: event.target.value as BookingAnchorStatus,
              })
            }
            disabled={disabled}
            className={inputClass}
          >
            <option value="PLANNED">计划中 · 暂不进入 AI 行程</option>
            <option value="CONFIRMED">已确认 · 可作为硬约束</option>
          </select>
        </FieldLabel>
      </div>
      <div className="mt-4">
        <FieldLabel label="名称">
          <input
            value={draft.title}
            onChange={(event) =>
              onChange({ ...draft, title: event.target.value })
            }
            disabled={disabled}
            placeholder="例如：G123 杭州东 → 黄山北"
            className={inputClass}
          />
        </FieldLabel>
      </div>
      <div className="mt-4 grid gap-4 sm:grid-cols-2">
        <FieldLabel label="开始时间">
          <input
            type="datetime-local"
            value={draft.startsAt ?? ""}
            onChange={(event) =>
              onChange({ ...draft, startsAt: event.target.value || null })
            }
            disabled={disabled}
            className={inputClass}
          />
        </FieldLabel>
        <FieldLabel label="结束时间">
          <input
            type="datetime-local"
            value={draft.endsAt ?? ""}
            onChange={(event) =>
              onChange({ ...draft, endsAt: event.target.value || null })
            }
            disabled={disabled}
            className={inputClass}
          />
        </FieldLabel>
      </div>
      <div className="mt-4 grid gap-4 sm:grid-cols-2">
        <FieldLabel label="地点">
          <input
            value={draft.location ?? ""}
            onChange={(event) =>
              onChange({ ...draft, location: event.target.value || null })
            }
            disabled={disabled}
            placeholder="车站、酒店或场馆"
            className={inputClass}
          />
        </FieldLabel>
        <FieldLabel label="订单号 / 参考号">
          <input
            value={draft.reference ?? ""}
            onChange={(event) =>
              onChange({ ...draft, reference: event.target.value || null })
            }
            disabled={disabled}
            placeholder="可选"
            className={inputClass}
          />
        </FieldLabel>
      </div>
      <div className="mt-4 grid gap-4 sm:grid-cols-2">
        <FieldLabel label="提醒时间">
          <input
            type="datetime-local"
            value={draft.remindAt ?? ""}
            onChange={(event) =>
              onChange({ ...draft, remindAt: event.target.value || null })
            }
            disabled={disabled}
            className={inputClass}
          />
        </FieldLabel>
        <FieldLabel label="备注">
          <input
            value={draft.notes ?? ""}
            onChange={(event) =>
              onChange({ ...draft, notes: event.target.value || null })
            }
            disabled={disabled}
            placeholder="取票、入住或集合说明"
            className={inputClass}
          />
        </FieldLabel>
      </div>
      <button
        type="button"
        onClick={onSubmit}
        disabled={disabled}
        className="mt-5 inline-flex min-h-11 items-center gap-2 rounded-full bg-seal px-6 py-3 text-[12px] text-paper hover:bg-seal-deep disabled:opacity-45"
      >
        {disabled ? (
          <LoaderCircle size={14} className="animate-spin" />
        ) : (
          <Check size={14} />
        )}
        我已核对，保存这项
      </button>
    </div>
  );
}

function AnchorRow({
  anchor,
  members,
  busy,
  onConfirm,
  onDelete,
}: {
  anchor: BookingAnchor;
  members: ReadinessMember[];
  busy: boolean;
  onConfirm: (anchor: BookingAnchor) => Promise<void>;
  onDelete: (anchor: BookingAnchor) => Promise<void>;
}) {
  const editor = members.find(
    (member) => member.id === anchor.updatedByMemberId,
  );
  const Icon = anchorIcon(anchor.kind);
  return (
    <li className="grid gap-4 rounded-2xl border border-line bg-paper px-4 py-4 sm:grid-cols-[auto_1fr_auto] sm:items-center sm:px-5">
      <span
        className={`grid h-10 w-10 place-items-center rounded-xl ${
          anchor.status === "CONFIRMED"
            ? "bg-dai text-paper"
            : anchor.status === "CANCELLED"
              ? "bg-paper-dim text-ink-faint"
              : "bg-seal/[0.08] text-seal"
        }`}
      >
        <Icon size={17} strokeWidth={1.7} />
      </span>
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          <p className="truncate text-[13px] font-[630]">{anchor.title}</p>
          <AnchorStatus status={anchor.status} />
          {anchor.source === "PREFILL" && (
            <span className="rounded-full bg-paper-dim px-2 py-1 text-[9px] text-ink-faint">
              AI 预填 · 已人工确认
            </span>
          )}
        </div>
        <div className="mt-1.5 flex flex-wrap gap-x-4 gap-y-1 text-[10px] text-ink-faint">
          {anchor.startsAt && (
            <span className="inline-flex items-center gap-1">
              <Clock3 size={11} />
              {formatDateTime(anchor.startsAt)}
            </span>
          )}
          {anchor.location && (
            <span className="inline-flex items-center gap-1">
              <MapPin size={11} />
              {anchor.location}
            </span>
          )}
          {editor && (
            <span className="inline-flex items-center gap-1">
              <MemberFace member={editor} size="sm" />
              {editor.displayName}更新
            </span>
          )}
        </div>
      </div>
      <div className="flex items-center gap-1 sm:justify-end">
        {anchor.status === "PLANNED" && (
          <button
            type="button"
            onClick={() => void onConfirm(anchor)}
            disabled={busy}
            className="rounded-full border border-ok/20 px-3 py-2 text-[10px] text-ok hover:bg-ok/[0.05] disabled:opacity-40"
          >
            标为已确认
          </button>
        )}
        <button
          type="button"
          onClick={() => {
            if (window.confirm(`确定移除“${anchor.title}”吗？`)) {
              void onDelete(anchor);
            }
          }}
          disabled={busy}
          aria-label={`删除${anchor.title}`}
          className="rounded-full p-2.5 text-ink-faint hover:bg-seal/[0.05] hover:text-seal disabled:opacity-40"
        >
          <Trash2 size={14} />
        </button>
      </div>
    </li>
  );
}

function ModeButton({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`inline-flex items-center gap-1.5 rounded-full px-4 py-2 text-[11px] ${
        active ? "bg-dai text-paper" : "text-ink-soft"
      }`}
    >
      {children}
    </button>
  );
}

function AnchorStatus({ status }: { status: BookingAnchorStatus }) {
  const config = {
    PLANNED: ["计划中", "bg-seal/[0.06] text-seal"],
    CONFIRMED: ["已确认", "bg-ok/[0.07] text-ok"],
    CANCELLED: ["已取消", "bg-paper-dim text-ink-faint"],
  } as const;
  return (
    <span className={`rounded-full px-2 py-1 text-[9px] ${config[status][1]}`}>
      {config[status][0]}
    </span>
  );
}

function anchorIcon(kind: BookingAnchorKind) {
  if (kind === "TRANSPORT") return TrainFront;
  if (kind === "LODGING") return Hotel;
  if (kind === "RESERVATION") return TicketCheck;
  return CalendarClock;
}

function toIso(value?: string | null) {
  if (!value) return null;
  const date = new Date(value);
  return Number.isFinite(date.getTime()) ? date.toISOString() : value;
}

function toLocalDateTime(value?: string | null) {
  if (!value) return null;
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return value;
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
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
