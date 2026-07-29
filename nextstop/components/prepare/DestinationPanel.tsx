"use client";

import { motion, useReducedMotion } from "framer-motion";
import { Check, MapPin, Stamp } from "lucide-react";
import type {
  DestinationChoice,
  ReadinessMember,
} from "@/lib/readiness-types";
import {
  ConfirmationPair,
  PaperPanel,
  SectionHeading,
} from "./PreparePrimitives";

export default function DestinationPanel({
  destination,
  members,
  busy,
  onConfirm,
}: {
  destination: DestinationChoice;
  members: ReadinessMember[];
  busy: boolean;
  onConfirm: () => Promise<void>;
}) {
  const reduce = useReducedMotion();
  const current = members.find((member) => member.isCurrent);
  const confirmedByCurrent = destination.confirmations.some(
    (item) =>
      item.memberId === current?.id && item.status === "CONFIRMED",
  );

  return (
    <PaperPanel className="overflow-hidden">
      <SectionHeading
        eyebrow="FINAL DESTINATION"
        title="最终目的地"
        description="只有两个人都在同一版目的地上盖章，后续行程才会把它当作正式答案。"
      />
      <div className="relative p-5 sm:p-7">
        <div className="pointer-events-none absolute right-6 top-5 select-none font-serif text-[72px] leading-none text-line/45">
          终
        </div>
        {destination.cityId ? (
          <div className="relative grid gap-6 md:grid-cols-[1fr_auto] md:items-end">
            <div>
              <p className="flex items-center gap-2 text-[11px] tracking-[0.16em] text-ink-faint">
                <MapPin size={13} />
                共同答案 · 第 {destination.revision} 版
              </p>
              <h3 className="mt-3 font-serif text-4xl tracking-[0.08em] sm:text-5xl">
                {destination.cityName ?? "等待城市资料"}
              </h3>
              <div className="mt-5">
                <ConfirmationPair
                  members={members}
                  confirmations={destination.confirmations}
                />
              </div>
            </div>

            {destination.finalized ? (
              <motion.div
                initial={reduce ? false : { opacity: 0, rotate: -14, scale: 0.8 }}
                animate={{ opacity: 1, rotate: -7, scale: 1 }}
                className="seal-stamp h-20 w-20 text-center text-[12px] leading-5"
              >
                双方
                <br />
                已确认
              </motion.div>
            ) : (
              <button
                type="button"
                onClick={() => void onConfirm()}
                disabled={busy || confirmedByCurrent}
                className="inline-flex min-h-11 items-center justify-center gap-2 rounded-full bg-seal px-6 py-3 text-[13px] text-paper transition-colors hover:bg-seal-deep disabled:cursor-not-allowed disabled:opacity-45"
              >
                {confirmedByCurrent ? <Check size={15} /> : <Stamp size={15} />}
                {busy
                  ? "正在落印…"
                  : confirmedByCurrent
                    ? "我的确认已提交"
                    : "我确认这座城市"}
              </button>
            )}
          </div>
        ) : (
          <div className="relative rounded-2xl border border-dashed border-line bg-paper-dim/35 px-6 py-10 text-center">
            <MapPin size={22} className="mx-auto text-ink-faint" />
            <p className="mt-3 font-serif text-xl">还没有待确认的目的地</p>
            <p className="mx-auto mt-2 max-w-lg text-[12px] leading-6 text-ink-faint">
              先完成城市匹配。准备页会在这里汇总双方最终确认，而不会替你们偷偷做决定。
            </p>
          </div>
        )}
      </div>
    </PaperPanel>
  );
}
