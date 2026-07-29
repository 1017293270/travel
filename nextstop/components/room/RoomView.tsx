"use client";

import { useState, type ChangeEvent, type FormEvent } from "react";
import Link from "next/link";
import { motion, useReducedMotion } from "framer-motion";
import {
  ArrowRight,
  Check,
  Clock3,
  Copy,
  ImagePlus,
  MapPin,
  RefreshCw,
  UsersRound,
  Wallet,
} from "lucide-react";
import RoomAvatar from "./RoomAvatar";
import AvatarEditor from "@/components/avatar/AvatarEditor";
import {
  buildAvatarFormData,
  DEFAULT_AVATAR_CROP,
  validateAvatarFile,
} from "@/components/avatar/avatar-utils";
import { useRoom } from "@/hooks/useRoom";
import { formatDateRange } from "@/lib/date";
import { EASE } from "@/lib/motion";
import { getApiError } from "@/lib/request";
import { readinessApi } from "@/lib/readiness-api";
import type { Room, RoomMember } from "@/lib/room-types";
import { roomApi } from "@/lib/travel-api";

export default function RoomView({ code }: { code: string }) {
  const reduce = useReducedMotion();
  const { room, setRoom, loading, error, refresh } = useRoom(code);
  const [copied, setCopied] = useState(false);

  if (loading) return <RoomSkeleton />;
  if (error || !room) {
    return <RoomError message={error ?? "没有找到这个旅行房间"} onRetry={refresh} />;
  }
  if (!room.currentMemberId) {
    return <JoinRoom roomName={room.name} code={room.code} onJoined={setRoom} />;
  }

  const currentMember = room.members.find(
    (member) => member.id === room.currentMemberId,
  )!;
  const partner = room.members.find(
    (member) => member.id !== room.currentMemberId,
  );

  const copyInvite = async () => {
    const inviteUrl = `${window.location.origin}/room/${room.code}`;
    await navigator.clipboard.writeText(
      `来和我一起制定「${room.name}」：${inviteUrl}\n房间码：${room.code}`,
    );
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1_800);
  };

  return (
    <main className="mx-auto max-w-[1200px] px-5 py-10 md:px-8 md:py-16">
      <motion.header
        initial={reduce ? false : { opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.46, ease: EASE }}
        className="grid gap-8 border-b border-line pb-12 md:grid-cols-[1fr_auto] md:items-end"
      >
        <div>
          <p className="text-[13px] tracking-[0.2em] text-ink-faint">
            双人旅行房间
          </p>
          <h1 className="mt-4 font-serif text-4xl leading-[1.15] tracking-wide md:text-5xl">
            {room.name}
          </h1>
          <div className="mt-6 flex flex-wrap gap-x-6 gap-y-3 text-[13px] text-ink-soft">
            <span className="flex items-center gap-2">
              <Clock3 size={15} strokeWidth={1.75} className="text-ink-faint" />
              {formatDateRange(room.startDate, room.endDate)}
            </span>
            <span className="flex items-center gap-2">
              <Wallet size={15} strokeWidth={1.75} className="text-ink-faint" />
              人均预算 ¥{room.budget}
            </span>
          </div>
        </div>
        <div className="rounded-2xl bg-paper-dim px-5 py-4 md:min-w-64">
          <p className="text-[12px] text-ink-faint">旅行房间码</p>
          <div className="mt-1 flex items-center justify-between gap-5">
            <strong className="font-[630] tracking-[0.24em] text-ink">
              {room.code}
            </strong>
            <button
              type="button"
              onClick={copyInvite}
              className="flex items-center gap-1.5 rounded-full border border-line bg-paper px-3 py-1.5 text-[12px] text-ink-soft transition-colors hover:border-ink-faint"
            >
              {copied ? (
                <Check size={14} strokeWidth={1.75} className="text-ok" />
              ) : (
                <Copy size={14} strokeWidth={1.75} />
              )}
              {copied ? "已复制" : "邀请朋友"}
            </button>
          </div>
        </div>
      </motion.header>

      <section className="py-12 md:py-16">
        <div className="flex items-end justify-between gap-6">
          <div>
            <h2 className="text-xl font-[630]">同行的人</h2>
            <p className="mt-2 text-[13px] text-ink-faint">
              两个人都准备好后，就可以独立选择目的地。
            </p>
          </div>
          <span className="text-[13px] text-ink-faint tabular-nums">
            {room.members.length}/2
          </span>
        </div>

        <div className="mt-8 grid gap-5 md:grid-cols-2">
          <MemberCard
            member={currentMember}
            isCurrent
            roomCode={room.code}
            onAvatarUploaded={(avatarUrl) =>
              setRoom((current) =>
                current
                  ? {
                      ...current,
                      members: current.members.map((member) =>
                        member.id === current.currentMemberId
                          ? { ...member, avatarUrl }
                          : member,
                      ),
                    }
                  : current,
              )
            }
          />
          {partner ? (
            <MemberCard member={partner} />
          ) : (
            <WaitingMember code={room.code} onCopy={copyInvite} />
          )}
        </div>
      </section>

      <section className="border-t border-line py-12">
        <div className="grid gap-6 md:grid-cols-[1fr_auto] md:items-center">
          <div>
            <p className="text-[13px] tracking-[0.2em] text-ink-faint">
              下一步
            </p>
            <h2 className="mt-3 font-serif text-2xl">
              {getNextStepTitle(currentMember, partner)}
            </h2>
            <p className="mt-3 max-w-2xl text-[14px] leading-[1.8] text-ink-soft">
              {getNextStepDescription(currentMember, partner)}
            </p>
          </div>
          <NextStepAction roomCode={room.code} current={currentMember} partner={partner} />
        </div>
      </section>
    </main>
  );
}

function MemberCard({
  member,
  isCurrent = false,
  roomCode,
  onAvatarUploaded,
}: {
  member: RoomMember;
  isCurrent?: boolean;
  roomCode?: string;
  onAvatarUploaded?: (avatarUrl: string | null) => void;
}) {
  return (
    <article
      className="rounded-2xl border-t-2 bg-paper p-6 shadow-card"
      style={{ borderTopColor: member.color }}
    >
      <div className="flex items-start justify-between gap-5">
        <div className="flex items-center gap-4">
          {isCurrent && roomCode ? (
            <AvatarEditor
              code={roomCode}
              member={member}
              onUploaded={onAvatarUploaded}
            />
          ) : (
            <RoomAvatar member={member} size="lg" />
          )}
          <div>
            <h3 className="text-[16px] font-[630]">
              {member.displayName}
              {isCurrent && (
                <span className="ml-2 text-[12px] font-normal text-ink-faint">
                  你
                </span>
              )}
            </h3>
            <p className="mt-1 flex items-center gap-1.5 text-[13px] text-ink-faint">
              <MapPin size={13} strokeWidth={1.75} />
              {member.departureCity}出发
            </p>
          </div>
        </div>
        <span
          className={`rounded-full px-3 py-1 text-[12px] ${
            member.preferencesCompleted
              ? "bg-ok/10 text-ok"
              : "bg-paper-dim text-ink-faint"
          }`}
        >
          {member.preferencesCompleted ? "偏好已填写" : "等待填写"}
        </span>
      </div>
      {member.interests.length > 0 && (
        <div className="mt-5 flex flex-wrap gap-2">
          {member.interests.map((interest) => (
            <span
              key={interest}
              className="rounded-full border border-line px-3 py-1 text-[12px] text-ink-soft"
            >
              {interest}
            </span>
          ))}
        </div>
      )}
    </article>
  );
}

function WaitingMember({
  code,
  onCopy,
}: {
  code: string;
  onCopy: () => void;
}) {
  return (
    <article className="flex min-h-40 items-center justify-center rounded-2xl border border-dashed border-line bg-paper-dim/40 p-6 text-center">
      <div>
        <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-full border border-line bg-paper text-ink-faint">
          <UsersRound size={20} strokeWidth={1.5} />
        </span>
        <p className="mt-4 text-[14px] text-ink-soft">还差一个朋友</p>
        <button
          type="button"
          onClick={onCopy}
          className="mt-2 text-[13px] text-seal underline-offset-4 hover:underline"
        >
          复制邀请链接或房间码 {code}
        </button>
      </div>
    </article>
  );
}

function getNextStepTitle(
  current: RoomMember,
  partner: RoomMember | undefined,
) {
  if (!current.preferencesCompleted) return "先告诉我们你喜欢怎样旅行";
  if (!partner) return "你的部分已经准备好了";
  if (!partner.preferencesCompleted) return "等朋友提交自己的偏好";
  return "两个人都准备好了";
}

function getNextStepDescription(
  current: RoomMember,
  partner: RoomMember | undefined,
) {
  if (!current.preferencesCompleted) {
    return "节奏和兴趣只需要一分钟。双方提交后，系统会用它们解释为什么某座城市更适合你们。";
  }
  if (!partner) {
    return "邀请朋友加入即可继续。你提交的偏好已经安全保存，刷新或换个时间回来也不会丢失。";
  }
  if (!partner.preferencesCompleted) {
    return "为了避免互相迁就，暂时不会展示你的选择。对方提交后再一起进入目的地探索。";
  }
  return "接下来可以分别为城市表态，只有双方都完成后才揭晓共同喜欢。";
}

function NextStepAction({
  roomCode,
  current,
  partner,
}: {
  roomCode: string;
  current: RoomMember;
  partner: RoomMember | undefined;
}) {
  if (!current.preferencesCompleted) {
    return (
      <Link
        href={`/room/${roomCode}/preferences`}
        className="inline-flex items-center justify-center gap-2 rounded-full bg-seal px-8 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep"
      >
        填写我的偏好
        <ArrowRight size={16} strokeWidth={1.75} />
      </Link>
    );
  }
  if (partner?.preferencesCompleted) {
    return (
      <Link
        href={`/room/${roomCode}/explore`}
        className="inline-flex items-center justify-center gap-2 rounded-full bg-seal px-8 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep"
      >
        开始探索目的地
        <ArrowRight size={16} strokeWidth={1.75} />
      </Link>
    );
  }
  return (
    <span className="inline-flex items-center justify-center gap-2 rounded-full border border-line px-7 py-3 text-[14px] text-ink-faint">
      <RefreshCw size={15} strokeWidth={1.75} />
      正在等待
    </span>
  );
}

function JoinRoom({
  roomName,
  code,
  onJoined,
}: {
  roomName: string;
  code: string;
  onJoined: (room: Room) => void;
}) {
  const [displayName, setDisplayName] = useState("");
  const [departureCity, setDepartureCity] = useState("");
  const [avatarFile, setAvatarFile] = useState<File | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const joinedRoom = await roomApi.join(code, {
        displayName,
        departureCity,
      });
      if (avatarFile) {
        try {
          await readinessApi.uploadAvatar(
            joinedRoom.code,
            await buildAvatarFormData(avatarFile, DEFAULT_AVATAR_CROP),
          );
        } catch {
          // Joining is complete even when the optional media upload fails.
        }
      }
      onJoined(joinedRoom);
    } catch (requestError) {
      setError(getApiError(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="mx-auto grid min-h-[calc(100dvh-64px)] max-w-[1000px] gap-10 px-5 py-12 md:grid-cols-[1fr_420px] md:items-center md:px-8">
      <section>
        <p className="text-[13px] tracking-[0.2em] text-ink-faint">
          朋友邀请你加入
        </p>
        <h1 className="mt-5 font-serif text-4xl leading-[1.15] tracking-wide md:text-5xl">
          {roomName}
        </h1>
        <p className="mt-6 max-w-md text-[15px] leading-[1.8] text-ink-soft">
          加入后，你们会分别填写偏好。你的选择在双方提交前不会提前揭晓。
        </p>
      </section>
      <form className="rounded-2xl bg-paper p-7 shadow-card" onSubmit={submit}>
        <h2 className="text-xl font-[630]">先留下你的旅行身份</h2>
        <label className="mt-6 block">
          <span className="mb-2 block text-[13px] text-ink-soft">你的名字</span>
          <input
            value={displayName}
            onChange={(event) => setDisplayName(event.target.value)}
            className="w-full rounded-lg border border-line bg-paper px-4 py-3 text-[14px] outline-none transition-colors focus:border-dai"
            placeholder="朋友认识你的称呼"
            required
          />
        </label>
        <label className="mt-5 block">
          <span className="mb-2 block text-[13px] text-ink-soft">出发城市</span>
          <input
            value={departureCity}
            onChange={(event) => setDepartureCity(event.target.value)}
            className="w-full rounded-lg border border-line bg-paper px-4 py-3 text-[14px] outline-none transition-colors focus:border-dai"
            placeholder="例如：杭州"
            required
          />
        </label>
        <label className="mt-5 flex cursor-pointer items-center gap-3 rounded-xl border border-dashed border-line bg-paper-dim/45 px-4 py-3 hover:border-ink-faint">
          <span className="grid h-9 w-9 place-items-center rounded-full bg-paper text-seal">
            <ImagePlus size={16} />
          </span>
          <span className="min-w-0 flex-1">
            <span className="block text-[13px] text-ink-soft">
              {avatarFile ? "头像已选择" : "添加头像（可跳过）"}
            </span>
            <span className="block truncate text-[11px] text-ink-faint">
              {avatarFile?.name ?? "JPEG / PNG，最大 2 MB"}
            </span>
          </span>
          <input
            type="file"
            accept="image/jpeg,image/png"
            className="sr-only"
            onChange={(event: ChangeEvent<HTMLInputElement>) => {
              const next = event.target.files?.[0];
              event.target.value = "";
              if (!next) return;
              const validation = validateAvatarFile(next);
              if (!validation.ok) {
                setError(validation.message);
                return;
              }
              setError(null);
              setAvatarFile(next);
            }}
          />
        </label>
        <button
          type="submit"
          disabled={submitting}
          className="mt-6 flex w-full items-center justify-center gap-2 rounded-full bg-seal px-7 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep disabled:opacity-60"
        >
          {submitting ? "正在加入…" : "加入这趟旅行"}
          {!submitting && <ArrowRight size={16} strokeWidth={1.75} />}
        </button>
        <p className="mt-4 min-h-5 text-[13px] text-seal" role="status">
          {error}
        </p>
      </form>
    </main>
  );
}

function RoomSkeleton() {
  return (
    <main className="mx-auto min-h-[calc(100dvh-64px)] max-w-[1200px] animate-pulse px-5 py-16 md:px-8">
      <div className="h-4 w-32 rounded-full bg-paper-dim" />
      <div className="mt-6 h-14 w-2/3 max-w-lg rounded-2xl bg-paper-dim" />
      <div className="mt-12 grid gap-5 border-t border-line pt-16 md:grid-cols-2">
        <div className="h-44 rounded-2xl bg-paper-dim" />
        <div className="h-44 rounded-2xl bg-paper-dim" />
      </div>
    </main>
  );
}

function RoomError({
  message,
  onRetry,
}: {
  message: string;
  onRetry: () => Promise<void>;
}) {
  return (
    <main className="mx-auto flex min-h-[calc(100dvh-64px)] max-w-xl items-center px-5 text-center">
      <div className="w-full">
        <p className="font-serif text-3xl">这张地图没有铺开</p>
        <p className="mt-4 text-[14px] leading-[1.8] text-ink-soft">{message}</p>
        <div className="mt-7 flex justify-center gap-3">
          <button
            type="button"
            onClick={() => void onRetry()}
            className="rounded-full bg-seal px-6 py-3 text-[14px] text-paper"
          >
            重新加载
          </button>
          <Link
            href="/start"
            className="rounded-full border border-line px-6 py-3 text-[14px] text-ink-soft"
          >
            返回创建旅行
          </Link>
        </div>
      </div>
    </main>
  );
}
