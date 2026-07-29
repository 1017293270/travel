"use client";

import {
  useEffect,
  useId,
  useRef,
  useState,
  type ChangeEvent,
  type CSSProperties,
} from "react";
import { useQueryClient } from "@tanstack/react-query";
import { AnimatePresence, motion, useReducedMotion } from "framer-motion";
import {
  Camera,
  ImagePlus,
  LoaderCircle,
  RotateCcw,
  Trash2,
  X,
} from "lucide-react";
import Avatar from "@/components/Avatar";
import type { RoomMember } from "@/lib/room-types";
import { getApiError } from "@/lib/request";
import { readinessApi } from "@/lib/readiness-api";
import { queryKeys, roomApi } from "@/lib/travel-api";
import {
  avatarInitials,
  buildAvatarFormData,
  DEFAULT_AVATAR_CROP,
  normalizeAvatarCrop,
  validateAvatarFile,
  type AvatarCropTransform,
} from "./avatar-utils";

export interface AvatarEditorProps {
  code: string;
  member: Pick<RoomMember, "displayName" | "color"> & {
    avatarUrl?: string | null;
  };
  onUploaded?: (avatarUrl: string | null) => void;
  className?: string;
}

export default function AvatarEditor({
  code,
  member,
  onUploaded,
  className = "",
}: AvatarEditorProps) {
  const reduce = useReducedMotion();
  const queryClient = useQueryClient();
  const titleId = useId();
  const triggerButton = useRef<HTMLButtonElement>(null);
  const wasOpen = useRef(false);
  const fileInput = useRef<HTMLInputElement>(null);
  const [open, setOpen] = useState(false);
  const [file, setFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [savedUrl, setSavedUrl] = useState(member.avatarUrl ?? null);
  const [nickname, setNickname] = useState(member.displayName);
  const [crop, setCrop] =
    useState<AvatarCropTransform>(DEFAULT_AVATAR_CROP);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => setSavedUrl(member.avatarUrl ?? null), [member.avatarUrl]);
  useEffect(() => setNickname(member.displayName), [member.displayName]);

  useEffect(
    () => () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    },
    [previewUrl],
  );

  useEffect(() => {
    if (!open) return;
    const close = (event: KeyboardEvent) => {
      if (event.key === "Escape" && !uploading) setOpen(false);
    };
    window.addEventListener("keydown", close);
    return () => window.removeEventListener("keydown", close);
  }, [open, uploading]);

  useEffect(() => {
    if (open) {
      wasOpen.current = true;
      return;
    }
    if (!wasOpen.current) return;
    wasOpen.current = false;
    window.requestAnimationFrame(() => triggerButton.current?.focus());
  }, [open]);

  const chooseFile = (event: ChangeEvent<HTMLInputElement>) => {
    const nextFile = event.target.files?.[0];
    event.target.value = "";
    if (!nextFile) return;
    const validation = validateAvatarFile(nextFile);
    if (!validation.ok) {
      setError(validation.message);
      setOpen(true);
      return;
    }
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setFile(nextFile);
    setPreviewUrl(URL.createObjectURL(nextFile));
    setCrop(DEFAULT_AVATAR_CROP);
    setError(null);
    setOpen(true);
  };

  const saveProfile = async () => {
    const nextNickname = nickname.trim();
    if (!nextNickname) {
      setError("昵称不能为空。");
      return;
    }
    setUploading(true);
    setError(null);
    try {
      if (nextNickname !== member.displayName) {
        await roomApi.updateMe(code, nextNickname);
      }
      if (file) {
        const result = await readinessApi.uploadAvatar(
          code,
          await buildAvatarFormData(file, crop),
        );
        setSavedUrl(result.avatarUrl);
        onUploaded?.(result.avatarUrl);
        setFile(null);
        if (previewUrl) URL.revokeObjectURL(previewUrl);
        setPreviewUrl(null);
      }
      await queryClient.invalidateQueries({ queryKey: queryKeys.room(code) });
      setOpen(false);
    } catch (uploadError) {
      // savedUrl is intentionally untouched: a failed upload keeps the old avatar.
      setError(getApiError(uploadError));
    } finally {
      setUploading(false);
    }
  };

  const removeAvatar = async () => {
    setUploading(true);
    setError(null);
    try {
      await readinessApi.deleteAvatar(code);
      setSavedUrl(null);
      onUploaded?.(null);
      await queryClient.invalidateQueries({ queryKey: queryKeys.room(code) });
    } catch (removeError) {
      setError(getApiError(removeError));
    } finally {
      setUploading(false);
    }
  };

  const updateCrop = (
    field: keyof Pick<AvatarCropTransform, "zoom" | "offsetX" | "offsetY">,
    value: number,
  ) => {
    setCrop((current) =>
      normalizeAvatarCrop({ ...current, [field]: value }),
    );
  };

  return (
    <>
      <input
        ref={fileInput}
        type="file"
        accept="image/jpeg,image/png"
        className="sr-only"
        onChange={chooseFile}
      />
      <button
        ref={triggerButton}
        type="button"
        onClick={() => setOpen(true)}
        aria-label={`更换${member.displayName}的头像`}
        className={`group relative inline-flex shrink-0 rounded-full outline-none ring-offset-2 ring-offset-paper focus-visible:ring-2 focus-visible:ring-seal ${className}`}
      >
        <Avatar
          traveler={{
            name: member.displayName,
            color: member.color,
            imageUrl: savedUrl,
          }}
          size="lg"
          ring
        />
        <span className="absolute -bottom-0.5 -right-0.5 grid h-6 w-6 place-items-center rounded-full border-2 border-paper bg-seal text-paper shadow-sm transition-transform group-hover:scale-105">
          <Camera size={11} strokeWidth={2} />
        </span>
      </button>

      <AnimatePresence>
        {open && (
          <motion.div
            className="fixed inset-0 z-[80] flex items-end justify-center bg-ink/45 p-0 backdrop-blur-sm sm:items-center sm:p-6"
            initial={reduce ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onMouseDown={(event) => {
              if (event.target === event.currentTarget && !uploading) {
                setOpen(false);
              }
            }}
          >
            <motion.section
              role="dialog"
              aria-modal="true"
              aria-labelledby={titleId}
              initial={reduce ? false : { opacity: 0, y: 24, scale: 0.98 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 18, scale: 0.98 }}
              transition={{ duration: 0.24, ease: [0.16, 1, 0.3, 1] }}
              className="max-h-[92dvh] w-full overflow-y-auto rounded-t-[28px] bg-paper p-6 shadow-2xl sm:max-w-[560px] sm:rounded-[28px] sm:p-8"
            >
              <div className="flex items-start justify-between gap-6">
                <div>
                  <p className="text-[11px] tracking-[0.2em] text-seal">
                    旅行身份
                  </p>
                  <h2 id={titleId} className="mt-2 font-serif text-2xl">
                    让朋友一眼认出你
                  </h2>
                  <p className="mt-2 text-[12px] leading-6 text-ink-faint">
                    照片仅在这间双人旅行房里展示。
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  disabled={uploading}
                  aria-label="关闭头像编辑器"
                  className="rounded-full p-2 text-ink-faint hover:bg-paper-dim hover:text-ink disabled:opacity-40"
                >
                  <X size={18} />
                </button>
              </div>

              <label className="mt-7 block">
                <span className="mb-2 block text-[11px] text-ink-faint">
                  房间昵称
                </span>
                <input
                  value={nickname}
                  maxLength={40}
                  onChange={(event) => setNickname(event.target.value)}
                  className="w-full rounded-xl border border-line bg-paper px-4 py-3 text-[13px] outline-none transition-colors focus:border-dai"
                  autoComplete="nickname"
                />
              </label>

              <div className="mt-7 grid gap-7 sm:grid-cols-[220px_1fr] sm:items-center">
                <div className="mx-auto">
                  <div className="relative h-52 w-52 overflow-hidden rounded-full border-[8px] border-paper-dim bg-paper-dim shadow-inner">
                    {previewUrl ? (
                      <img
                        src={previewUrl}
                        alt="头像裁剪预览"
                        className="h-full w-full select-none object-cover"
                        draggable={false}
                        style={previewStyle(crop)}
                      />
                    ) : (
                      <div
                        className="grid h-full w-full place-items-center font-serif text-5xl text-paper"
                        style={{ backgroundColor: member.color }}
                      >
                        {avatarInitials(member.displayName)}
                      </div>
                    )}
                    <span className="pointer-events-none absolute inset-0 rounded-full ring-1 ring-inset ring-ink/10" />
                  </div>
                </div>

                <div className="space-y-5">
                  <button
                    type="button"
                    onClick={() => fileInput.current?.click()}
                    className="inline-flex w-full items-center justify-center gap-2 rounded-full border border-line bg-paper px-5 py-3 text-[13px] text-ink transition-colors hover:border-ink-faint"
                  >
                    <ImagePlus size={15} />
                    {file ? "重新选择照片" : "选择一张照片"}
                  </button>
                  <CropControl
                    label="缩放"
                    value={crop.zoom}
                    min={1}
                    max={3}
                    step={0.05}
                    onChange={(value) => updateCrop("zoom", value)}
                  />
                  <CropControl
                    label="左右位置"
                    value={crop.offsetX}
                    min={-100}
                    max={100}
                    step={1}
                    onChange={(value) => updateCrop("offsetX", value)}
                  />
                  <CropControl
                    label="上下位置"
                    value={crop.offsetY}
                    min={-100}
                    max={100}
                    step={1}
                    onChange={(value) => updateCrop("offsetY", value)}
                  />
                  <button
                    type="button"
                    onClick={() => setCrop(DEFAULT_AVATAR_CROP)}
                    className="inline-flex items-center gap-1.5 text-[12px] text-ink-faint hover:text-ink"
                  >
                    <RotateCcw size={13} />
                    复位裁剪
                  </button>
                </div>
              </div>

              {error && (
                <p
                  className="mt-6 rounded-xl border border-seal/20 bg-seal/[0.04] px-4 py-3 text-[12px] leading-6 text-seal"
                  role="alert"
                >
                  {error} 旧头像已保留，你可以直接重试。
                </p>
              )}

              <div className="mt-7 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
                {savedUrl && (
                  <button
                    type="button"
                    onClick={removeAvatar}
                    disabled={uploading}
                    className="inline-flex items-center justify-center gap-2 rounded-full px-4 py-3 text-[12px] text-seal disabled:opacity-40 sm:mr-auto"
                  >
                    <Trash2 size={14} />
                    移除头像
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  disabled={uploading}
                  className="rounded-full border border-line px-6 py-3 text-[13px] text-ink-soft disabled:opacity-40"
                >
                  暂不更换
                </button>
                <button
                  type="button"
                  onClick={saveProfile}
                  disabled={uploading || !nickname.trim()}
                  className="inline-flex items-center justify-center gap-2 rounded-full bg-seal px-7 py-3 text-[13px] text-paper hover:bg-seal-deep disabled:opacity-60"
                >
                  {uploading && <LoaderCircle size={15} className="animate-spin" />}
                  {uploading ? "正在保存…" : "保存资料"}
                </button>
              </div>
            </motion.section>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  );
}

function CropControl({
  label,
  value,
  min,
  max,
  step,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  step: number;
  onChange: (value: number) => void;
}) {
  return (
    <label className="block">
      <span className="mb-2 flex items-center justify-between text-[11px] text-ink-faint">
        {label}
        <span className="tabular-nums">
          {label === "缩放" ? `${value.toFixed(2)}×` : Math.round(value)}
        </span>
      </span>
      <input
        type="range"
        value={value}
        min={min}
        max={max}
        step={step}
        onChange={(event) => onChange(Number(event.target.value))}
        className="h-1.5 w-full cursor-pointer accent-seal"
      />
    </label>
  );
}

function previewStyle(crop: AvatarCropTransform): CSSProperties {
  return {
    transform: `translate(${crop.offsetX / 4}%, ${crop.offsetY / 4}%) scale(${crop.zoom}) rotate(${crop.rotation}deg)`,
    transformOrigin: "center",
  };
}
