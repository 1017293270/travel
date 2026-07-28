"use client";

import { useLayoutEffect, useRef, type RefObject } from "react";
import { useGSAP } from "@gsap/react";
import { gsap } from "gsap";
import {
  Check,
  ChevronLeft,
  ChevronRight,
  Hand,
  MapPinned,
  MousePointer2,
  X,
  ZoomIn,
} from "lucide-react";

if (typeof window !== "undefined") {
  gsap.registerPlugin(useGSAP);
}

export type MapTutorialStep = 0 | 1 | 2;

export const MAP_TUTORIAL_STORAGE_KEY = "nextstop:map-tutorial:v1";

const STEP_COUNT = 3;

export default function MapTutorial({
  open,
  step,
  reducedMotion,
  onStepChange,
  onDismiss,
  onComplete,
  returnFocusRef,
}: {
  open: boolean;
  step: MapTutorialStep;
  reducedMotion: boolean;
  onStepChange: (step: MapTutorialStep) => void;
  onDismiss: () => void;
  onComplete: () => void;
  returnFocusRef: RefObject<HTMLButtonElement | null>;
}) {
  const rootRef = useRef<HTMLDivElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);

  useLayoutEffect(() => {
    if (!open) return;
    closeButtonRef.current?.focus({ preventScroll: true });

    const handleEscape = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      event.preventDefault();
      onDismiss();
      returnFocusRef.current?.focus();
    };
    window.addEventListener("keydown", handleEscape);
    return () => {
      window.removeEventListener("keydown", handleEscape);
    };
  }, [onDismiss, open, returnFocusRef, step]);

  useGSAP(
    () => {
      if (!open || reducedMotion) return;

      const timeline = gsap.timeline({
        defaults: { ease: "power2.out" },
      });
      timeline
        .fromTo(
          "[data-map-guide-shade]",
          { autoAlpha: 0 },
          { autoAlpha: 1, duration: 0.45, ease: "none" },
        )
        .fromTo(
          "[data-map-guide-card]",
          { autoAlpha: 0, y: 20 },
          { autoAlpha: 1, y: 0, duration: 0.75 },
          "<+25%",
        )
        .fromTo(
          "[data-map-guide-meta]",
          { autoAlpha: 0, y: 10 },
          { autoAlpha: 1, y: 0, duration: 0.75 },
          "<+30%",
        );
    },
    {
      scope: rootRef,
      dependencies: [open, reducedMotion],
      revertOnUpdate: true,
    },
  );

  useGSAP(
    () => {
      if (!open || reducedMotion) return;

      const timeline = gsap.timeline({
        defaults: { ease: "power2.out" },
      });
      timeline
        .fromTo(
          "[data-map-guide-pane]",
          { autoAlpha: 0, y: -24 },
          { autoAlpha: 1, y: 0, duration: 0.3, ease: "power2.inOut" },
        )
        .fromTo(
          "[data-map-guide-item]",
          { autoAlpha: 0, y: 10 },
          {
            autoAlpha: 1,
            y: 0,
            duration: 0.6,
            stagger: 0.1,
          },
          "<+30%",
        );

      if (step === 0) {
        const gesture = gsap.timeline({ repeat: 1, repeatDelay: 0.25 });
        gesture
          .fromTo(
            "[data-map-guide-pointer]",
            { autoAlpha: 0, y: 12 },
            { autoAlpha: 1, y: 0, duration: 0.4, ease: "power2.out" },
          )
          .to("[data-map-guide-pointer]", {
            y: -14,
            duration: 0.55,
            ease: "power2.inOut",
          })
          .to("[data-map-guide-pointer]", {
            y: 0,
            duration: 0.55,
            ease: "power2.inOut",
          })
          .fromTo(
            "[data-map-guide-pinch-left]",
            { autoAlpha: 0, x: 0 },
            {
              autoAlpha: 1,
              x: -12,
              duration: 0.5,
              ease: "power2.inOut",
            },
            "<",
          )
          .fromTo(
            "[data-map-guide-pinch-right]",
            { autoAlpha: 0, x: 0 },
            {
              autoAlpha: 1,
              x: 12,
              duration: 0.5,
              ease: "power2.inOut",
            },
            "<",
          );
        timeline.add(gesture, "<+25%");
      }

      if (step === 1) {
        const selectProvince = gsap.timeline({ repeat: 1, repeatDelay: 0.3 });
        selectProvince
          .fromTo(
            "[data-map-guide-pointer]",
            { autoAlpha: 0, x: -18, y: 14 },
            {
              autoAlpha: 1,
              x: 22,
              y: -12,
              duration: 0.65,
              ease: "power2.inOut",
            },
          )
          .fromTo(
            "[data-map-guide-ring]",
            { autoAlpha: 0, y: 8 },
            { autoAlpha: 1, y: 0, duration: 0.3 },
            ">-20%",
          )
          .to("[data-map-guide-ring]", {
            autoAlpha: 0.25,
            duration: 0.35,
            ease: "power2.inOut",
          });
        timeline.add(selectProvince, "<+25%");
      }

      if (step === 2) {
        timeline.fromTo(
          "[data-map-guide-choice]",
          { autoAlpha: 0, y: 12 },
          {
            autoAlpha: 1,
            y: 0,
            duration: 0.6,
            stagger: 0.12,
          },
          "<+20%",
        );
      }
    },
    {
      scope: rootRef,
      dependencies: [open, reducedMotion, step],
      revertOnUpdate: true,
    },
  );

  if (!open) return null;

  return (
    <div
      ref={rootRef}
      className="pointer-events-none fixed inset-0 z-[60] sm:absolute sm:z-30"
    >
      <div
        data-map-guide-shade
        className="absolute inset-0 bg-ink/[0.08] backdrop-blur-[1px]"
      />

      <section
        data-map-guide-card
        role="dialog"
        aria-modal="false"
        aria-labelledby="map-tutorial-title"
        aria-describedby="map-tutorial-description"
        className="pointer-events-auto absolute inset-x-3 bottom-[calc(5.5rem+env(safe-area-inset-bottom))] max-h-[calc(100dvh-7rem)] overflow-y-auto rounded-2xl border border-white/70 bg-paper shadow-card backdrop-blur-xl sm:bottom-4 sm:left-4 sm:right-auto sm:max-h-none sm:w-[430px] sm:overflow-hidden sm:bg-paper/95"
      >
        <div className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <div data-map-guide-meta className="flex items-center gap-2">
            <h2
              id="map-tutorial-title"
              className="text-[12px] tracking-[0.16em] text-seal outline-none"
            >
              地图使用指南
            </h2>
            <span className="text-[12px] tabular-nums text-ink-faint">
              0{step + 1} / 0{STEP_COUNT}
            </span>
          </div>
          <button
            ref={closeButtonRef}
            type="button"
            autoFocus
            onClick={() => {
              onDismiss();
              returnFocusRef.current?.focus();
            }}
            className="flex h-11 w-11 items-center justify-center rounded-full text-ink-faint transition-colors hover:bg-paper-dim hover:text-ink"
            aria-label="跳过地图使用指南"
          >
            <X size={15} />
          </button>
        </div>

        <div className="flex gap-1.5 px-5 pt-4" aria-hidden="true">
          {Array.from({ length: STEP_COUNT }).map((_, index) => (
            <span
              key={index}
              className={`h-0.5 flex-1 rounded-full transition-colors ${
                index < step
                  ? "bg-dai"
                  : index === step
                    ? "bg-seal"
                    : "bg-line"
              }`}
            />
          ))}
        </div>

        <p className="sr-only" aria-live="polite">
          {getStepLiveText(step)}
        </p>

        <div
          key={step}
          id="map-tutorial-description"
          data-map-guide-pane
          className="px-5 pb-5 pt-4"
        >
          <TutorialIllustration step={step} />
          <TutorialCopy step={step} />

          <div
            data-map-guide-item
            className="mt-5 flex items-center justify-between gap-3"
          >
            {step > 0 ? (
              <button
                type="button"
                onClick={() =>
                  onStepChange((step - 1) as MapTutorialStep)
                }
                className="inline-flex min-h-11 items-center gap-1 rounded-full px-2 py-2 text-[13px] text-ink-faint transition-colors hover:text-ink"
              >
                <ChevronLeft size={14} />
                上一步
              </button>
            ) : (
              <button
                type="button"
                onClick={() => {
                  onDismiss();
                  returnFocusRef.current?.focus();
                }}
                className="min-h-11 rounded-full px-2 py-2 text-[13px] text-ink-faint transition-colors hover:text-ink"
              >
                跳过
              </button>
            )}

            {step < 2 ? (
              <button
                type="button"
                onClick={() =>
                  onStepChange((step + 1) as MapTutorialStep)
                }
                className="inline-flex min-h-11 items-center gap-2 rounded-full bg-dai px-5 py-2.5 text-[13px] text-paper transition-colors hover:bg-dai-deep"
              >
                {step === 0 ? "试着选省份" : "继续"}
                <ChevronRight size={14} />
              </button>
            ) : (
              <button
                type="button"
                onClick={() => {
                  onComplete();
                  returnFocusRef.current?.focus();
                }}
                className="inline-flex min-h-11 items-center gap-2 rounded-full bg-seal px-5 py-2.5 text-[13px] text-paper transition-colors hover:bg-seal-deep"
              >
                <Check size={14} />
                开始挑城市
              </button>
            )}
          </div>
        </div>
      </section>
    </div>
  );
}

function TutorialCopy({ step }: { step: MapTutorialStep }) {
  if (step === 0) {
    return (
      <div className="mt-4">
        <p data-map-guide-item className="font-serif text-[22px] text-ink">
          先把地图调到舒服的尺度
        </p>
        <p
          data-map-guide-item
          className="mt-2 text-[13px] leading-6 text-ink-soft"
        >
          滚动鼠标滚轮、双指开合，或使用右上角的加减按钮。放大后可用鼠标拖动，手机上用双指移动地图。
        </p>
      </div>
    );
  }

  if (step === 1) {
    return (
      <div className="mt-4">
        <p data-map-guide-item className="font-serif text-[22px] text-ink">
          点一个省份，地图会替你靠近
        </p>
        <p
          data-map-guide-item
          className="mt-2 text-[13px] leading-6 text-ink-soft"
        >
          试着点击地图上红色描边的省份，或任选一个感兴趣的地方。选中后，右侧会出现这个省份的城市。
        </p>
      </div>
    );
  }

  return (
    <div className="mt-4">
      <p data-map-guide-item className="font-serif text-[22px] text-ink">
        给城市留下你的真实偏好
      </p>
      <p
        data-map-guide-item
        className="mt-2 text-[13px] leading-6 text-ink-soft"
      >
        地图红点只用于打开城市详情；在城市卡片上选择“很想去”或“可以考虑”才会计入候选。累计选择
        3-10 座后封存，好友提交后再一起揭晓。
      </p>
    </div>
  );
}

function getStepLiveText(step: MapTutorialStep) {
  if (step === 0) return "步骤一：缩放和拖动地图。";
  if (step === 1) return "步骤二：点击省份查看城市。";
  return "步骤三：在城市卡片上标记偏好。";
}

function TutorialIllustration({ step }: { step: MapTutorialStep }) {
  if (step === 0) {
    return (
      <div
        data-map-guide-item
        className="relative flex h-20 items-center justify-center overflow-hidden rounded-xl border border-line bg-paper-dim"
        aria-hidden="true"
      >
        <div className="absolute inset-x-8 top-1/2 h-px bg-line" />
        <div className="absolute left-1/2 top-1/2 h-10 w-10 -translate-x-1/2 -translate-y-1/2 rounded-full border border-line" />
        <span
          data-map-guide-pinch-left
          className="absolute left-1/2 top-1/2 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-seal"
        />
        <span
          data-map-guide-pinch-right
          className="absolute left-1/2 top-1/2 h-2 w-2 -translate-x-1/2 -translate-y-1/2 rounded-full bg-seal"
        />
        <div
          data-map-guide-pointer
          className="absolute right-[27%] top-[46%] rounded-full border border-line bg-paper p-2 text-dai shadow-card"
        >
          <MousePointer2 size={16} />
        </div>
        <div className="absolute bottom-2 left-3 flex items-center gap-1 text-[11px] text-ink-faint">
          <ZoomIn size={11} />
          滚轮 / 双指
        </div>
        <div className="absolute bottom-2 right-3 flex items-center gap-1 text-[11px] text-ink-faint">
          <Hand size={11} />
          拖动 / 双指移动
        </div>
      </div>
    );
  }

  if (step === 1) {
    return (
      <div
        data-map-guide-item
        className="relative flex h-20 items-center justify-center overflow-hidden rounded-xl border border-line bg-paper-dim"
        aria-hidden="true"
      >
        <MapPinned size={34} className="text-dai" strokeWidth={1.4} />
        <span
          data-map-guide-ring
          className="absolute left-1/2 top-1/2 h-12 w-12 -translate-x-1/2 -translate-y-1/2 rounded-full border border-seal/60"
        />
        <span
          data-map-guide-pointer
          className="absolute left-[38%] top-[58%] text-seal"
        >
          <MousePointer2 size={18} />
        </span>
        <span className="absolute bottom-2 right-3 text-[11px] text-ink-faint">
          点击任意省份
        </span>
      </div>
    );
  }

  return (
    <div
      data-map-guide-item
      className="flex h-20 items-center justify-center gap-2 rounded-xl border border-line bg-paper-dim px-3"
      aria-hidden="true"
    >
      <span
        data-map-guide-choice
        className="rounded-full border border-seal bg-seal px-3 py-1.5 text-[11px] text-paper"
      >
        很想去
      </span>
      <span
        data-map-guide-choice
        className="rounded-full border border-line bg-paper px-3 py-1.5 text-[11px] text-ink-soft"
      >
        可以考虑
      </span>
      <span
        data-map-guide-choice
        className="rounded-full border border-line bg-paper px-3 py-1.5 text-[11px] text-ink-faint"
      >
        明确不去
      </span>
    </div>
  );
}
