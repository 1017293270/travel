"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { motion, useReducedMotion } from "framer-motion";
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  BrainCircuit,
  Check,
  LoaderCircle,
  Map,
  RefreshCw,
  ShieldCheck,
  UsersRound,
} from "lucide-react";
import { ErrorState, LoadingState } from "@/components/data/DataState";
import RoomAvatar from "@/components/room/RoomAvatar";
import { useRoom } from "@/hooks/useRoom";
import type { MatchItem, MatchResponse } from "@/lib/api-types";
import { EASE } from "@/lib/motion";
import { getApiError } from "@/lib/request";
import {
  readinessApi,
  readinessQueryKey,
} from "@/lib/readiness-api";
import type {
  MemberConfirmation,
  ReadinessMember,
} from "@/lib/readiness-types";
import type { RoomMember } from "@/lib/room-types";
import { catalogApi, queryKeys, roomApi } from "@/lib/travel-api";

export default function MatchView({ code }: { code: string }) {
  const reduce = useReducedMotion();
  const queryClient = useQueryClient();
  const [step, setStep] = useState(reduce ? 3 : 0);
  const [choiceNotice, setChoiceNotice] = useState<string | null>(null);
  const { room } = useRoom(code);
  const matchQuery = useQuery({
    queryKey: queryKeys.match(code),
    queryFn: () => roomApi.match(code),
    refetchInterval: (query) => (query.state.data?.revealed ? false : 4_000),
  });
  const votesQuery = useQuery({
    queryKey: queryKeys.votes(code),
    queryFn: () => roomApi.voteState(code),
    refetchInterval: (query) => (query.state.data?.revealed ? false : 4_000),
  });
  const readinessQuery = useQuery({
    queryKey: readinessQueryKey(code),
    queryFn: () => readinessApi.get(code),
    refetchInterval: 10_000,
  });
  const chooseDestinationMutation = useMutation({
    mutationFn: (cityId: string) => {
      const readiness = readinessQuery.data;
      const match = matchQuery.data;
      if (!readiness || !match) {
        throw new Error("准备信息仍在加载，请稍后再试。");
      }
      return readinessApi.chooseDestination(code, {
        cityId,
        matchRound: match.round ?? 1,
        matchFingerprint: getMatchFingerprint(match),
        confirmed: true,
        expectedRevision: readiness.revision,
      });
    },
    onSuccess: async (snapshot) => {
      setChoiceNotice(
        snapshot.destination.finalized
          ? "你们已经确认同一座城市，可以开始完善行前准备了。"
          : "你的选择已确认，正在等待伙伴选择同一座城市。",
      );
      await queryClient.invalidateQueries({
        queryKey: readinessQueryKey(code),
      });
    },
    onError: async (error) => {
      setChoiceNotice(getApiError(error));
      await queryClient.invalidateQueries({
        queryKey: readinessQueryKey(code),
      });
    },
  });

  useEffect(() => {
    if (!matchQuery.data?.revealed || reduce) {
      setStep(reduce && matchQuery.data?.revealed ? 3 : 0);
      return;
    }
    const timers = [
      window.setTimeout(() => setStep(1), 500),
      window.setTimeout(() => setStep(2), 1_250),
      window.setTimeout(() => setStep(3), 2_100),
    ];
    return () => timers.forEach(window.clearTimeout);
  }, [matchQuery.data?.revealed, reduce]);

  if (matchQuery.isPending) {
    return (
      <main className="min-h-[calc(100dvh-64px)] bg-dai-deep px-5 py-20 text-paper">
        <div className="mx-auto max-w-[900px]">
          <LoadingState label="正在确认双方的封存状态…" />
        </div>
      </main>
    );
  }

  if (matchQuery.error) {
    return (
      <main className="min-h-[calc(100dvh-64px)] bg-dai-deep px-5 py-20 text-paper">
        <div className="mx-auto max-w-[900px] [&_*]:border-paper/15 [&_*]:text-paper/70">
          <ErrorState
            message={getApiError(matchQuery.error)}
            onRetry={() => void matchQuery.refetch()}
          />
        </div>
      </main>
    );
  }

  const match = matchQuery.data;
  const voteState = votesQuery.data;
  if (!match?.revealed) {
    return (
      <main className="grid min-h-[calc(100dvh-64px)] place-items-center bg-dai-deep px-5 py-16 text-paper">
        <motion.section
          initial={reduce ? false : { opacity: 0, y: 18 }}
          animate={{ opacity: 1, y: 0 }}
          className="w-full max-w-xl text-center"
        >
          <span className="mx-auto flex h-16 w-16 items-center justify-center rounded-full border border-paper/15 bg-paper/[0.04]">
            <UsersRound size={25} strokeWidth={1.4} />
          </span>
          <p className="mt-7 text-[12px] tracking-[0.22em] text-paper/45">
            BLIND CHOICE
          </p>
          <h1 className="mt-4 font-serif text-3xl leading-tight md:text-4xl">
            还差一次封存，
            <br />
            共同答案才会出现。
          </h1>
          <p className="mt-5 text-[14px] leading-7 text-paper/55">
            {match?.message ??
              (voteState?.submitted
                ? "你的选择已经安全保存，系统不会提前透露朋友的答案。"
                : "先完成 3–10 座正向候选，再封存自己的选择。")}
          </p>
          <div className="mt-8 flex flex-wrap justify-center gap-3">
            <Link
              href={`/room/${code}/explore`}
              className="inline-flex items-center gap-2 rounded-full bg-seal px-7 py-3 text-[14px] text-paper"
            >
              <ArrowLeft size={15} />
              返回我的选择
            </Link>
            <button
              type="button"
              onClick={() => void matchQuery.refetch()}
              className="inline-flex items-center gap-2 rounded-full border border-paper/20 px-7 py-3 text-[14px] text-paper/75"
            >
              <RefreshCw size={15} />
              刷新状态
            </button>
          </div>
        </motion.section>
      </main>
    );
  }

  const results = match.results ?? [];
  const readiness = readinessQuery.data;
  const destination = readiness?.destination;
  const members = mergeMembers(room?.members ?? [], readiness?.members ?? []);

  return (
    <main className="min-h-[calc(100dvh-64px)] overflow-hidden bg-dai-deep text-paper">
      <div className="mx-auto max-w-[1200px] px-5 py-16 md:px-8 md:py-24">
        <motion.p
          initial={reduce ? false : { opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          className="text-center text-[12px] tracking-[0.22em] text-paper/45"
        >
          第 {match.round ?? 1} 轮 · 双方选择已揭晓
        </motion.p>
        {step >= 1 && (
          <motion.h1
            initial={reduce ? false : { opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.55, ease: EASE }}
            className="mx-auto mt-6 max-w-3xl text-center font-serif text-3xl leading-[1.3] md:text-5xl"
          >
            你们的下一站，
            <br />
            有了共同的方向。
          </motion.h1>
        )}

        {step >= 2 && results.length > 0 && (
          <div className="mt-16 grid gap-6 md:grid-cols-2">
            {results.map((result, index) => (
              <MatchCard
                key={`${result.cityId}-${index}`}
                result={result}
                index={index}
                reduce={Boolean(reduce)}
                members={members}
                confirmations={
                  destination?.cityId === result.cityId
                    ? destination.confirmations
                    : []
                }
                selected={destination?.cityId === result.cityId}
                finalized={
                  destination?.finalized === true &&
                  destination.cityId === result.cityId
                }
                pending={
                  chooseDestinationMutation.isPending &&
                  chooseDestinationMutation.variables === result.cityId
                }
                disabled={
                  !readiness ||
                  chooseDestinationMutation.isPending ||
                  (destination?.finalized === true &&
                    destination.cityId === result.cityId)
                }
                onChoose={() => chooseDestinationMutation.mutate(result.cityId)}
              />
            ))}
          </div>
        )}

        {step >= 2 && results.length === 0 && (
          <div className="mx-auto mt-16 max-w-xl rounded-2xl border border-paper/15 bg-paper/[0.04] p-8 text-center">
            <Map size={24} className="mx-auto text-paper/50" />
            <h2 className="mt-4 font-serif text-2xl">这一轮没有直接交集</h2>
            <p className="mt-3 text-[13px] leading-7 text-paper/55">
              Java 匹配引擎没有找到双方都接受的折中城市。可以撤回本轮选择，再放宽一两座“可以考虑”。
            </p>
          </div>
        )}

        {step >= 3 && (
          <motion.section
            initial={reduce ? false : { opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            className="mt-14 border-t border-paper/10 pt-10"
          >
            <div className="mx-auto flex max-w-3xl flex-col items-center text-center">
              <p className="flex items-center gap-2 text-[12px] text-paper/45">
                <ShieldCheck size={14} />
                排名由确定性规则计算，AI 只负责解释，不会偷偷改变结果
              </p>
              {readinessQuery.error && (
                <p className="mt-4 flex items-center gap-2 rounded-full border border-seal/35 bg-seal/10 px-4 py-2 text-[12px] text-paper/70">
                  <AlertTriangle size={14} />
                  准备服务暂时不可用，匹配结果仍可正常查看。
                </p>
              )}
              {choiceNotice && (
                <p className="mt-4 text-[12px] leading-6 text-paper/65" role="status">
                  {choiceNotice}
                </p>
              )}
              <div className="mt-7 flex flex-wrap justify-center gap-3">
                {destination?.finalized ? (
                  <>
                    <Link
                      href={`/room/${code}/prepare`}
                      className="inline-flex items-center gap-2 rounded-full bg-seal px-8 py-3.5 text-[14px] text-paper transition-colors hover:bg-seal-deep"
                    >
                      完善行前准备
                      <ArrowRight size={16} />
                    </Link>
                    <Link
                      href={`/room/${code}/plan`}
                      className="inline-flex items-center gap-2 rounded-full border border-paper/20 px-8 py-3.5 text-[14px] text-paper/80"
                    >
                      查看行程
                      <ArrowRight size={16} />
                    </Link>
                  </>
                ) : (
                  <Link
                    href={`/room/${code}/prepare`}
                    className="inline-flex items-center gap-2 rounded-full border border-paper/20 bg-paper/[0.04] px-8 py-3.5 text-[14px] text-paper/80"
                  >
                    查看双方确认进度
                    <ArrowRight size={16} />
                  </Link>
                )}
                <Link
                  href={`/room/${code}/explore`}
                  className="inline-flex items-center gap-2 rounded-full border border-paper/20 px-8 py-3.5 text-[14px] text-paper/80"
                >
                  <Map size={15} />
                  回到地图
                </Link>
              </div>
            </div>
          </motion.section>
        )}
      </div>
    </main>
  );
}

function MatchCard({
  result,
  index,
  reduce,
  members,
  confirmations,
  selected,
  finalized,
  pending,
  disabled,
  onChoose,
}: {
  result: MatchItem;
  index: number;
  reduce: boolean;
  members: RoomMember[];
  confirmations: MemberConfirmation[];
  selected: boolean;
  finalized: boolean;
  pending: boolean;
  disabled: boolean;
  onChoose: () => void;
}) {
  const cityQuery = useQuery({
    queryKey: queryKeys.city(result.cityId),
    queryFn: () => catalogApi.city(result.cityId),
    enabled: !result.city,
  });
  const city = result.city ?? cityQuery.data;
  const reasons =
    result.reasons ??
    (result.explanation ? [result.explanation] : ["匹配证据正在整理中"]);

  return (
    <motion.article
      initial={reduce ? { opacity: 1 } : { opacity: 0, rotateY: 65, scale: 0.96 }}
      animate={{ opacity: 1, rotateY: 0, scale: 1 }}
      transition={{ delay: reduce ? 0 : index * 0.22, duration: 0.65, ease: EASE }}
      style={{ transformPerspective: 1200 }}
      className="relative overflow-hidden rounded-2xl border border-paper/15 bg-paper/[0.045] p-7 md:p-9"
    >
      <span className="absolute right-6 top-6 flex h-11 w-11 rotate-[-7deg] items-center justify-center rounded-md border-2 border-seal text-sm text-seal">
        {result.rank ?? index + 1}
      </span>
      <p className="text-[10px] tracking-[0.22em] text-paper/35">
        {city?.pinyin?.toUpperCase() ?? "MATCHED CITY"}
      </p>
      <h2 className="mt-3 font-serif text-3xl md:text-4xl">
        {city?.name ?? result.cityId}
      </h2>
      {typeof result.score === "number" && (
        <p className="mt-2 text-[12px] text-paper/45">
          匹配度 {Math.round(result.score * (result.score <= 1 ? 100 : 1))}%
        </p>
      )}
      <ul className="mt-7 space-y-3">
        {reasons.map((reason, reasonIndex) => (
          <li
            key={`${reason}-${reasonIndex}`}
            className="flex gap-3 text-[13px] leading-7 text-paper/72"
          >
            <span className="mt-3 h-1 w-1 shrink-0 rounded-full bg-seal" />
            {reason}
          </li>
        ))}
      </ul>
      {result.fit && (
        <div className="mt-7 grid gap-2 border-t border-paper/10 pt-5 text-[12px] text-paper/48">
          {result.fit.pace && <p>节奏 · {result.fit.pace}</p>}
          {result.fit.budget && <p>预算 · {result.fit.budget}</p>}
          {result.fit.season && <p>季节 · {result.fit.season}</p>}
        </div>
      )}
      {!result.explanation && (
        <p className="mt-5 flex items-center gap-2 text-[11px] text-paper/35">
          <BrainCircuit size={13} />
          MiniMax 解释未生成时，仅展示规则引擎证据
        </p>
      )}
      <div className="mt-7 flex flex-col gap-4 border-t border-paper/10 pt-5 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="text-[10px] tracking-[0.16em] text-paper/35">
            DESTINATION CONFIRMATION
          </p>
          <div className="mt-2 flex items-center gap-2">
            {members.slice(0, 2).map((member) => {
              const confirmed = confirmations.some(
                (item) =>
                  item.memberId === member.id && item.status === "CONFIRMED",
              );
              return (
                <span
                  key={member.id}
                  className={`relative rounded-full transition-opacity ${
                    selected && confirmed ? "opacity-100" : "opacity-45"
                  }`}
                  title={`${member.displayName}${confirmed ? "已确认" : "待确认"}`}
                >
                  <RoomAvatar member={member} size="sm" ring={confirmed} />
                  {selected && confirmed && (
                    <span className="absolute -bottom-0.5 -right-0.5 grid h-4 w-4 place-items-center rounded-full bg-ok text-paper">
                      <Check size={10} strokeWidth={3} />
                    </span>
                  )}
                </span>
              );
            })}
            <span className="ml-1 text-[11px] text-paper/45">
              {finalized
                ? "双方已确认"
                : selected
                  ? `${confirmedCount(confirmations)}/2 已确认`
                  : "等待选择"}
            </span>
          </div>
        </div>
        <button
          type="button"
          onClick={onChoose}
          disabled={disabled}
          className={`inline-flex shrink-0 items-center justify-center gap-2 rounded-full px-5 py-2.5 text-[12px] transition-colors disabled:cursor-not-allowed disabled:opacity-45 ${
            finalized
              ? "border border-ok/40 bg-ok/10 text-paper"
              : selected
                ? "border border-paper/20 text-paper/80"
                : "bg-seal text-paper hover:bg-seal-deep"
          }`}
        >
          {pending ? (
            <LoaderCircle size={14} className="animate-spin" />
          ) : finalized ? (
            <Check size={14} />
          ) : (
            <Map size={14} />
          )}
          {pending
            ? "正在确认…"
            : finalized
              ? "共同目的地"
              : selected
                ? "已选择，等伙伴"
                : "选择为共同目的地"}
        </button>
      </div>
    </motion.article>
  );
}

function getMatchFingerprint(match: MatchResponse) {
  if (match.matchFingerprint) return match.matchFingerprint;
  if (match.fingerprint) return match.fingerprint;
  return [
    `round:${match.round ?? 1}`,
    ...match.results.map(
      (item) => `${item.cityId}:${item.rank ?? ""}:${item.score ?? ""}`,
    ),
  ].join("|");
}

function mergeMembers(
  roomMembers: readonly RoomMember[],
  readinessMembers: readonly ReadinessMember[],
): RoomMember[] {
  if (roomMembers.length > 0) return roomMembers.slice(0, 2);
  return readinessMembers.slice(0, 2).map((member) => ({
    id: member.id,
    displayName: member.displayName,
    departureCity: "",
    color: member.color,
    avatarUrl: member.avatarUrl,
    role: "GUEST",
    pace: null,
    interests: [],
    preferencesCompleted: false,
    joinedAt: "",
  }));
}

function confirmedCount(confirmations: readonly MemberConfirmation[]) {
  return confirmations.filter((item) => item.status === "CONFIRMED").length;
}
