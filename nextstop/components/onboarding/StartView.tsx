"use client";

import {
  useMemo,
  useState,
  type ChangeEvent,
  type FormEvent,
  type InputHTMLAttributes,
} from "react";
import { useRouter } from "next/navigation";
import { motion, useReducedMotion } from "framer-motion";
import {
  ArrowRight,
  ImagePlus,
  Link2,
  MapPinned,
  UsersRound,
} from "lucide-react";
import {
  buildAvatarFormData,
  DEFAULT_AVATAR_CROP,
  validateAvatarFile,
} from "@/components/avatar/avatar-utils";
import RouteArt from "@/components/home/RouteArt";
import { getDefaultTripDates } from "@/lib/date";
import { EASE } from "@/lib/motion";
import { getApiError } from "@/lib/request";
import { readinessApi } from "@/lib/readiness-api";
import { roomApi } from "@/lib/travel-api";

type Mode = "create" | "join";

interface CreateForm {
  name: string;
  startDate: string;
  endDate: string;
  budget: string;
  displayName: string;
  departureCity: string;
}

interface JoinForm {
  code: string;
  displayName: string;
  departureCity: string;
}

export default function StartView() {
  const router = useRouter();
  const reduce = useReducedMotion();
  const dates = useMemo(getDefaultTripDates, []);
  const [mode, setMode] = useState<Mode>("create");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [avatarFile, setAvatarFile] = useState<File | null>(null);
  const [createForm, setCreateForm] = useState<CreateForm>({
    name: "我们的下一站",
    startDate: dates.startDate,
    endDate: dates.endDate,
    budget: "4500",
    displayName: "",
    departureCity: "",
  });
  const [joinForm, setJoinForm] = useState<JoinForm>({
    code: "",
    displayName: "",
    departureCity: "",
  });

  const chooseMode = (nextMode: Mode) => {
    setMode(nextMode);
    setError(null);
  };

  const create = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const room = await roomApi.create({
        ...createForm,
        budget: Number(createForm.budget),
      });
      await uploadOptionalAvatar(room.code, avatarFile);
      router.push(`/room/${room.code}`);
    } catch (requestError) {
      setError(getApiError(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  const join = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    const code = joinForm.code.trim().toUpperCase();
    try {
      const room = await roomApi.join(code, {
        displayName: joinForm.displayName,
        departureCity: joinForm.departureCity,
      });
      await uploadOptionalAvatar(room.code, avatarFile);
      router.push(`/room/${room.code}`);
    } catch (requestError) {
      setError(getApiError(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="mx-auto grid min-h-[calc(100dvh-64px)] max-w-[1200px] gap-12 px-5 py-12 md:px-8 lg:grid-cols-[1fr_480px] lg:items-center lg:py-16">
      <motion.section
        initial={reduce ? false : { opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, ease: EASE }}
        className="max-w-xl"
      >
        <p className="text-[13px] tracking-[0.2em] text-ink-faint">
          两个人，一张共同地图
        </p>
        <h1 className="mt-5 font-serif text-4xl leading-[1.15] tracking-wide md:text-5xl">
          先建一个房间，
          <br />
          再决定去哪里。
        </h1>
        <p className="mt-6 max-w-md text-[15px] leading-[1.9] text-ink-soft">
          你们可以分开表达偏好，再一起揭晓共同喜欢。没有群聊刷屏，也不用反复迁就。
        </p>
        <div className="mt-7 max-w-lg">
          <RouteArt />
        </div>
        <div className="mt-4 grid gap-4 sm:grid-cols-3">
          {[
            { icon: UsersRound, label: "邀请一个朋友" },
            { icon: MapPinned, label: "分别选择目的地" },
            { icon: Link2, label: "共同排好行程" },
          ].map(({ icon: Icon, label }) => (
            <div
              key={label}
              className="flex items-center gap-2 border-t border-line pt-3 text-[13px] text-ink-soft"
            >
              <Icon size={15} strokeWidth={1.75} className="text-seal" />
              {label}
            </div>
          ))}
        </div>
      </motion.section>

      <motion.section
        initial={reduce ? false : { opacity: 0, y: 28 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.52, ease: EASE, delay: 0.08 }}
        className="rounded-2xl bg-paper p-6 shadow-card md:p-8"
      >
        <div
          className="grid grid-cols-2 rounded-full bg-paper-dim p-1"
          role="tablist"
          aria-label="旅行房间操作"
        >
          {[
            { value: "create" as const, label: "创建旅行" },
            { value: "join" as const, label: "加入朋友" },
          ].map((item) => (
            <button
              key={item.value}
              type="button"
              role="tab"
              aria-selected={mode === item.value}
              onClick={() => chooseMode(item.value)}
              className={`relative rounded-full px-4 py-2.5 text-[14px] transition-colors ${
                mode === item.value ? "text-paper" : "text-ink-soft hover:text-ink"
              }`}
            >
              {mode === item.value && (
                <motion.span
                  layoutId="start-mode"
                  className="absolute inset-0 rounded-full bg-dai"
                  transition={{ type: "spring", stiffness: 500, damping: 40 }}
                />
              )}
              <span className="relative">{item.label}</span>
            </button>
          ))}
        </div>

        {mode === "create" ? (
          <form className="mt-7 space-y-5" onSubmit={create}>
            <TextField
              label="旅行名称"
              name="name"
              value={createForm.name}
              onChange={(event) =>
                setCreateForm((current) => ({
                  ...current,
                  name: event.target.value,
                }))
              }
              placeholder="例如：十月往南走"
              required
            />
            <div className="grid grid-cols-2 gap-4">
              <TextField
                label="出发日期"
                type="date"
                name="startDate"
                value={createForm.startDate}
                onChange={(event) =>
                  setCreateForm((current) => ({
                    ...current,
                    startDate: event.target.value,
                  }))
                }
                required
              />
              <TextField
                label="结束日期"
                type="date"
                name="endDate"
                min={createForm.startDate}
                value={createForm.endDate}
                onChange={(event) =>
                  setCreateForm((current) => ({
                    ...current,
                    endDate: event.target.value,
                  }))
                }
                required
              />
            </div>
            <TextField
              label="人均预算"
              type="number"
              name="budget"
              min={300}
              max={100000}
              step={100}
              value={createForm.budget}
              onChange={(event) =>
                setCreateForm((current) => ({
                  ...current,
                  budget: event.target.value,
                }))
              }
              prefix="¥"
              required
            />
            <div className="grid grid-cols-2 gap-4">
              <TextField
                label="你的名字"
                name="displayName"
                value={createForm.displayName}
                onChange={(event) =>
                  setCreateForm((current) => ({
                    ...current,
                    displayName: event.target.value,
                  }))
                }
                placeholder="朋友认识你的称呼"
                autoComplete="nickname"
                required
              />
              <TextField
                label="出发城市"
                name="departureCity"
                value={createForm.departureCity}
                onChange={(event) =>
                  setCreateForm((current) => ({
                    ...current,
                    departureCity: event.target.value,
                  }))
                }
                placeholder="例如：上海"
                autoComplete="address-level2"
                required
              />
            </div>
            <AvatarFileField
              file={avatarFile}
              onChange={setAvatarFile}
              onError={setError}
            />
            <SubmitButton loading={submitting} label="创建并邀请朋友" />
          </form>
        ) : (
          <form className="mt-7 space-y-5" onSubmit={join}>
            <TextField
              label="旅行房间码"
              name="code"
              value={joinForm.code}
              onChange={(event) =>
                setJoinForm((current) => ({
                  ...current,
                  code: event.target.value
                    .toUpperCase()
                    .replace(/[^A-Z0-9]/g, "")
                    .slice(0, 6),
                }))
              }
              placeholder="输入 6 位房间码"
              className="font-[630] uppercase tracking-[0.24em]"
              autoComplete="off"
              required
            />
            <div className="grid grid-cols-2 gap-4">
              <TextField
                label="你的名字"
                name="displayName"
                value={joinForm.displayName}
                onChange={(event) =>
                  setJoinForm((current) => ({
                    ...current,
                    displayName: event.target.value,
                  }))
                }
                placeholder="朋友认识你的称呼"
                autoComplete="nickname"
                required
              />
              <TextField
                label="出发城市"
                name="departureCity"
                value={joinForm.departureCity}
                onChange={(event) =>
                  setJoinForm((current) => ({
                    ...current,
                    departureCity: event.target.value,
                  }))
                }
                placeholder="例如：杭州"
                autoComplete="address-level2"
                required
              />
            </div>
            <AvatarFileField
              file={avatarFile}
              onChange={setAvatarFile}
              onError={setError}
            />
            <SubmitButton loading={submitting} label="加入这趟旅行" />
          </form>
        )}

        <p
          className={`mt-4 min-h-6 text-[13px] ${
            error ? "text-seal" : "text-ink-faint"
          }`}
          role="status"
          aria-live="polite"
        >
          {error ?? "房间只允许两个人加入，链接不会公开展示。"}
        </p>
      </motion.section>
    </main>
  );
}

async function uploadOptionalAvatar(code: string, file: File | null) {
  if (!file) return;
  try {
    const body = await buildAvatarFormData(file, DEFAULT_AVATAR_CROP);
    await readinessApi.uploadAvatar(code, body);
  } catch (error) {
    // The room is already valid. Keep onboarding non-blocking and let the
    // profile editor offer the preserved crop again inside the room.
    if (typeof window !== "undefined") {
      window.sessionStorage.setItem(
        `avatar-upload-warning:${code}`,
        getApiError(error),
      );
    }
  }
}

function AvatarFileField({
  file,
  onChange,
  onError,
}: {
  file: File | null;
  onChange: (file: File | null) => void;
  onError: (message: string | null) => void;
}) {
  const choose = (event: ChangeEvent<HTMLInputElement>) => {
    const next = event.target.files?.[0] ?? null;
    event.target.value = "";
    if (!next) return;
    const validation = validateAvatarFile(next);
    if (!validation.ok) {
      onError(validation.message);
      return;
    }
    onError(null);
    onChange(next);
  };

  return (
    <label className="flex cursor-pointer items-center gap-3 rounded-xl border border-dashed border-line bg-paper-dim/45 px-4 py-3 transition-colors hover:border-ink-faint">
      <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-paper text-seal">
        <ImagePlus size={16} />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-[13px] text-ink-soft">
          {file ? "已选择头像" : "添加头像（可跳过）"}
        </span>
        <span className="mt-0.5 block truncate text-[11px] text-ink-faint">
          {file?.name ?? "JPEG / PNG，最大 2 MB，加入后仍可裁剪更换"}
        </span>
      </span>
      <input
        type="file"
        accept="image/jpeg,image/png"
        className="sr-only"
        onChange={choose}
      />
    </label>
  );
}

function TextField({
  label,
  prefix,
  className = "",
  ...props
}: InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  prefix?: string;
}) {
  return (
    <label className="block">
      <span className="mb-2 block text-[13px] text-ink-soft">{label}</span>
      <span className="flex items-center rounded-lg border border-line bg-paper transition-colors focus-within:border-dai">
        {prefix && (
          <span className="pl-4 text-[14px] text-ink-faint">{prefix}</span>
        )}
        <input
          {...props}
          className={`min-w-0 flex-1 rounded-lg bg-transparent px-4 py-3 text-[14px] text-ink outline-none placeholder:text-ink-faint ${
            prefix ? "pl-2" : ""
          } ${className}`}
        />
      </span>
    </label>
  );
}

function SubmitButton({
  loading,
  label,
}: {
  loading: boolean;
  label: string;
}) {
  return (
    <button
      type="submit"
      disabled={loading}
      className="flex w-full items-center justify-center gap-2 rounded-full bg-seal px-7 py-3.5 text-[15px] text-paper transition-colors hover:bg-seal-deep active:scale-[0.99] disabled:cursor-wait disabled:opacity-60"
    >
      {loading ? "正在准备房间…" : label}
      {!loading && <ArrowRight size={16} strokeWidth={1.75} />}
    </button>
  );
}
