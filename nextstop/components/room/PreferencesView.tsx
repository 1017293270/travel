"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { motion, useReducedMotion } from "framer-motion";
import { ArrowLeft, ArrowRight, Check, LockKeyhole } from "lucide-react";
import AvatarEditor from "@/components/avatar/AvatarEditor";
import { useRoom } from "@/hooks/useRoom";
import { EASE } from "@/lib/motion";
import { getApiError } from "@/lib/request";
import {
  interestOptions,
  paceOptions,
  type PaceValue,
} from "@/lib/room-types";
import { roomApi } from "@/lib/travel-api";

export default function PreferencesView({ code }: { code: string }) {
  const router = useRouter();
  const reduce = useReducedMotion();
  const { room, loading, error } = useRoom(code, false);
  const currentMember = useMemo(
    () =>
      room?.members.find((member) => member.id === room.currentMemberId) ?? null,
    [room],
  );
  const [pace, setPace] = useState<PaceValue | null>(null);
  const [interests, setInterests] = useState<string[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  useEffect(() => {
    if (!currentMember) return;
    setPace(currentMember.pace);
    setInterests(currentMember.interests);
  }, [currentMember]);

  const toggleInterest = (interest: string) => {
    setInterests((current) =>
      current.includes(interest)
        ? current.filter((item) => item !== interest)
        : current.length < 6
          ? [...current, interest]
          : current,
    );
  };

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!pace) {
      setSubmitError("请选择旅行节奏");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      await roomApi.preferences(code, { pace, interests });
      router.push(`/room/${code}`);
      router.refresh();
    } catch (requestError) {
      setSubmitError(getApiError(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) {
    return (
      <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[920px] animate-pulse px-5 py-16 md:px-8">
        <div className="h-12 w-2/3 rounded-2xl bg-paper-dim" />
        <div className="mt-12 h-44 rounded-2xl bg-paper-dim" />
        <div className="mt-8 h-56 rounded-2xl bg-paper-dim" />
      </main>
    );
  }

  if (error || !room || !currentMember) {
    return (
      <main className="mx-auto flex min-h-[calc(100dvh-64px)] max-w-xl items-center px-5 text-center">
        <div>
          <h1 className="font-serif text-3xl">还不能填写偏好</h1>
          <p className="mt-4 text-[14px] text-ink-soft">
            {error ?? "请先加入这个旅行房间。"}
          </p>
          <Link
            href={`/room/${code}`}
            className="mt-7 inline-flex rounded-full bg-seal px-7 py-3 text-[14px] text-paper"
          >
            返回旅行房间
          </Link>
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-[920px] px-5 py-10 md:px-8 md:py-16">
      <Link
        href={`/room/${code}`}
        className="inline-flex items-center gap-1.5 text-[13px] text-ink-faint transition-colors hover:text-ink"
      >
        <ArrowLeft size={15} strokeWidth={1.75} />
        返回旅行房间
      </Link>

      <motion.header
        initial={reduce ? false : { opacity: 0, y: 18 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: EASE }}
        className="mt-8 border-b border-line pb-10"
      >
        <div className="flex items-center gap-4">
          <AvatarEditor code={room.code} member={currentMember} />
          <div>
            <p className="text-[13px] text-ink-faint">
              {currentMember.displayName}的旅行偏好
            </p>
            <h1 className="mt-1 font-serif text-3xl tracking-wide md:text-4xl">
              你想怎样走这一程？
            </h1>
          </div>
        </div>
        <p className="mt-6 flex items-center gap-2 text-[13px] text-ink-faint">
          <LockKeyhole size={14} strokeWidth={1.75} />
          双方提交前不会展示具体选择，避免互相迁就。
        </p>
      </motion.header>

      <form className="py-10" onSubmit={submit}>
        <fieldset>
          <legend className="text-xl font-[630]">旅行节奏</legend>
          <p className="mt-2 text-[13px] text-ink-faint">选择最接近你的状态</p>
          <div className="mt-6 grid gap-4 md:grid-cols-3">
            {paceOptions.map((option) => {
              const selected = pace === option.value;
              return (
                <label
                  key={option.value}
                  className={`relative cursor-pointer rounded-2xl border p-5 transition-colors ${
                    selected
                      ? "border-dai bg-dai text-paper"
                      : "border-line bg-paper hover:border-ink-faint"
                  }`}
                >
                  <input
                    type="radio"
                    name="pace"
                    value={option.value}
                    checked={selected}
                    onChange={() => setPace(option.value)}
                    className="sr-only"
                  />
                  <span className="text-[15px] font-[630]">{option.title}</span>
                  <span
                    className={`mt-3 block text-[13px] leading-[1.7] ${
                      selected ? "text-paper/65" : "text-ink-faint"
                    }`}
                  >
                    {option.description}
                  </span>
                  {selected && (
                    <span className="absolute right-4 top-4">
                      <Check size={16} strokeWidth={1.75} />
                    </span>
                  )}
                </label>
              );
            })}
          </div>
        </fieldset>

        <fieldset className="mt-12">
          <legend className="text-xl font-[630]">这次更想体验什么</legend>
          <p className="mt-2 text-[13px] text-ink-faint">
            选择 1–6 项，之后还可以修改
          </p>
          <div className="mt-6 flex flex-wrap gap-3">
            {interestOptions.map((interest) => {
              const selected = interests.includes(interest);
              return (
                <button
                  key={interest}
                  type="button"
                  aria-pressed={selected}
                  onClick={() => toggleInterest(interest)}
                  className={`rounded-full border px-5 py-2.5 text-[14px] transition-colors ${
                    selected
                      ? "border-seal bg-seal text-paper"
                      : "border-line text-ink-soft hover:border-ink-faint hover:text-ink"
                  }`}
                >
                  {interest}
                </button>
              );
            })}
          </div>
        </fieldset>

        <div className="mt-12 flex flex-col items-start justify-between gap-5 border-t border-line pt-8 sm:flex-row sm:items-center">
          <p className="text-[13px] text-ink-faint" role="status" aria-live="polite">
            {submitError ??
              `已选择 ${interests.length} 项兴趣${interests.length >= 6 ? "，已达上限" : ""}`}
          </p>
          <button
            type="submit"
            disabled={submitting}
            className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-seal px-8 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep disabled:opacity-60 sm:w-auto"
          >
            {submitting ? "正在保存…" : "保存我的偏好"}
            {!submitting && <ArrowRight size={16} strokeWidth={1.75} />}
          </button>
        </div>
      </form>
    </main>
  );
}
