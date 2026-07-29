"use client";

import { useEffect, useMemo, useState } from "react";
import { Check, Save, SlidersHorizontal } from "lucide-react";
import type {
  PersonalConstraint,
  ReadinessMember,
  WalkingTolerance,
} from "@/lib/readiness-types";
import {
  FieldLabel,
  inputClass,
  MemberFace,
  PaperPanel,
  SectionHeading,
} from "./PreparePrimitives";

const TRANSPORT_OPTIONS = ["公共交通", "步行优先", "打车", "自驾"];
const DIET_OPTIONS = ["不吃辣", "素食", "清真", "海鲜过敏"];

export type PersonalConstraintDraft = Omit<
  PersonalConstraint,
  "memberId" | "updatedAt"
>;

export default function ConstraintsPanel({
  members,
  constraints,
  busy,
  onSave,
}: {
  members: ReadinessMember[];
  constraints: PersonalConstraint[];
  busy: boolean;
  onSave: (input: PersonalConstraintDraft) => Promise<void>;
}) {
  const currentMember = members.find((member) => member.isCurrent);
  const currentConstraint = constraints.find(
    (constraint) => constraint.memberId === currentMember?.id,
  );
  const [draft, setDraft] = useState<PersonalConstraintDraft>(() =>
    toDraft(currentConstraint),
  );
  const [saved, setSaved] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);

  useEffect(() => {
    setDraft(toDraft(currentConstraint));
  }, [currentConstraint]);

  const partnerRows = useMemo(
    () =>
      members
        .filter((member) => !member.isCurrent)
        .map((member) => ({
          member,
          constraint: constraints.find(
            (constraint) => constraint.memberId === member.id,
          ),
        })),
    [constraints, members],
  );

  const submit = async () => {
    setSaved(false);
    setLocalError(null);
    try {
      await onSave(draft);
      setSaved(true);
    } catch (error) {
      setLocalError(
        error instanceof Error ? error.message : "保存失败，请稍后重试。",
      );
    }
  };

  return (
    <PaperPanel>
      <SectionHeading
        eyebrow="PERSONAL LIMITS"
        title="个人约束"
        description="时间、体力和饮食不是偏好小字，而是排出可执行行程的硬条件。双方都能维护自己的部分。"
        action={
          <span className="inline-flex items-center gap-1.5 rounded-full bg-paper-dim px-3 py-1.5 text-[10px] text-ink-faint">
            <SlidersHorizontal size={12} />
            各自填写 · 彼此可见
          </span>
        }
      />

      <div className="grid gap-7 p-5 sm:p-7 lg:grid-cols-[minmax(0,1fr)_260px]">
        <div>
          <div className="mb-5 flex items-center gap-3">
            {currentMember && <MemberFace member={currentMember} />}
            <div>
              <p className="text-[13px] font-[630]">
                {currentMember?.displayName ?? "我的"}约束
              </p>
              <p className="mt-0.5 text-[11px] text-ink-faint">
                修改后会让待采用的新行程重新确认
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <FieldLabel label="每天最早开始">
              <input
                type="time"
                value={draft.earliestStartTime ?? ""}
                onChange={(event) =>
                  setDraft((current) => ({
                    ...current,
                    earliestStartTime: event.target.value || null,
                  }))
                }
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="每天最晚结束">
              <input
                type="time"
                value={draft.latestEndTime ?? ""}
                onChange={(event) =>
                  setDraft((current) => ({
                    ...current,
                    latestEndTime: event.target.value || null,
                  }))
                }
                className={inputClass}
              />
            </FieldLabel>
          </div>

          <FieldLabel label="步行接受度">
            <select
              value={draft.walkingTolerance ?? ""}
              onChange={(event) =>
                setDraft((current) => ({
                  ...current,
                  walkingTolerance:
                    (event.target.value as WalkingTolerance) || null,
                }))
              }
              className={`${inputClass} mt-0`}
            >
              <option value="">暂未填写</option>
              <option value="LIGHT">轻量 · 少走路，多休息</option>
              <option value="MODERATE">适中 · 一天约一万步</option>
              <option value="LONG">可以暴走 · 长距离也没问题</option>
            </select>
          </FieldLabel>

          <ToggleField
            label="交通倾向"
            options={TRANSPORT_OPTIONS}
            values={draft.transportPreferences}
            onChange={(transportPreferences) =>
              setDraft((current) => ({ ...current, transportPreferences }))
            }
          />
          <ToggleField
            label="饮食提醒"
            options={DIET_OPTIONS}
            values={draft.dietaryNeeds}
            onChange={(dietaryNeeds) =>
              setDraft((current) => ({ ...current, dietaryNeeds }))
            }
          />

          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <FieldLabel label="无障碍或身体需求" hint="用顿号分隔">
              <input
                value={draft.accessibilityNeeds.join("、")}
                onChange={(event) =>
                  setDraft((current) => ({
                    ...current,
                    accessibilityNeeds: splitList(event.target.value),
                  }))
                }
                placeholder="例如：避免连续爬楼、需要电梯"
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="其他必须知道的事">
              <input
                value={draft.notes ?? ""}
                onChange={(event) =>
                  setDraft((current) => ({
                    ...current,
                    notes: event.target.value || null,
                  }))
                }
                placeholder="例如：第二天上午需要远程开会"
                className={inputClass}
              />
            </FieldLabel>
          </div>

          <div className="mt-6 flex items-center gap-3">
            <button
              type="button"
              onClick={() => void submit()}
              disabled={busy || !currentMember}
              className="inline-flex min-h-11 items-center gap-2 rounded-full bg-dai px-6 py-3 text-[13px] text-paper hover:bg-dai-deep disabled:opacity-45"
            >
              <Save size={14} />
              {busy ? "正在保存…" : "保存我的约束"}
            </button>
            {saved && (
              <span className="inline-flex items-center gap-1 text-[11px] text-ok">
                <Check size={13} />
                已保存
              </span>
            )}
          </div>
          {localError && (
            <p className="mt-3 text-[11px] leading-5 text-seal" role="alert">
              {localError}
            </p>
          )}
        </div>

        <aside className="rounded-2xl bg-paper-dim/55 p-5">
          <p className="text-[10px] tracking-[0.18em] text-ink-faint">
            TRAVEL PARTNER
          </p>
          <h3 className="mt-2 font-serif text-lg">同行人的边界</h3>
          <div className="mt-5 space-y-5">
            {partnerRows.map(({ member, constraint }) => (
              <div key={member.id}>
                <div className="flex items-center gap-2.5">
                  <MemberFace member={member} size="sm" />
                  <p className="text-[12px] font-[630]">{member.displayName}</p>
                </div>
                {constraint ? (
                  <ul className="mt-3 space-y-1.5 text-[11px] leading-5 text-ink-soft">
                    <li>
                      时间：
                      {constraint.earliestStartTime || "未限"}
                      {" — "}
                      {constraint.latestEndTime || "未限"}
                    </li>
                    <li>
                      步行：
                      {walkingLabel(constraint.walkingTolerance)}
                    </li>
                    <li>
                      提醒：
                      {[
                        ...constraint.dietaryNeeds,
                        ...constraint.accessibilityNeeds,
                      ].join("、") || "暂无"}
                    </li>
                  </ul>
                ) : (
                  <p className="mt-3 text-[11px] leading-5 text-ink-faint">
                    对方还没有填写。你的内容已经保存，可以先继续整理预订。
                  </p>
                )}
              </div>
            ))}
            {partnerRows.length === 0 && (
              <p className="text-[11px] leading-5 text-ink-faint">
                等朋友加入后，这里会出现对方的时间和体力边界。
              </p>
            )}
          </div>
        </aside>
      </div>
    </PaperPanel>
  );
}

function ToggleField({
  label,
  options,
  values,
  onChange,
}: {
  label: string;
  options: string[];
  values: string[];
  onChange: (values: string[]) => void;
}) {
  return (
    <fieldset className="mt-5">
      <legend className="mb-2 text-[12px] text-ink-soft">{label}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => {
          const selected = values.includes(option);
          return (
            <button
              key={option}
              type="button"
              aria-pressed={selected}
              onClick={() =>
                onChange(
                  selected
                    ? values.filter((value) => value !== option)
                    : [...values, option],
                )
              }
              className={`rounded-full border px-3.5 py-2 text-[11px] transition-colors ${
                selected
                  ? "border-dai bg-dai text-paper"
                  : "border-line bg-paper text-ink-soft hover:border-ink-faint"
              }`}
            >
              {option}
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}

function toDraft(
  constraint: PersonalConstraint | undefined,
): PersonalConstraintDraft {
  return {
    earliestStartTime: constraint?.earliestStartTime ?? null,
    latestEndTime: constraint?.latestEndTime ?? null,
    walkingTolerance: constraint?.walkingTolerance ?? null,
    transportPreferences: [...(constraint?.transportPreferences ?? [])],
    dietaryNeeds: [...(constraint?.dietaryNeeds ?? [])],
    accessibilityNeeds: [...(constraint?.accessibilityNeeds ?? [])],
    notes: constraint?.notes ?? null,
  };
}

function splitList(value: string) {
  return value
    .split(/[、,，]/)
    .map((item) => item.trim())
    .filter(Boolean);
}

function walkingLabel(value?: WalkingTolerance | null) {
  if (value === "LIGHT") return "轻量";
  if (value === "MODERATE") return "适中";
  if (value === "LONG") return "长距离";
  return "未填写";
}
