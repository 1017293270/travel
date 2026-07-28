"use client";

import { useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { motion, useReducedMotion } from "framer-motion";
import { ArrowRight, KeyRound, LoaderCircle, ShieldCheck } from "lucide-react";
import { getApiError } from "@/lib/request";
import { adminApi } from "@/lib/travel-api";

export default function AdminLoginView() {
  const router = useRouter();
  const reduce = useReducedMotion();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await adminApi.login(username.trim(), password);
      const requested =
        typeof window === "undefined"
          ? null
          : new URLSearchParams(window.location.search).get("returnTo");
      const destination =
        requested?.startsWith("/admin/") && requested !== "/admin/login"
          ? requested
          : "/admin/dashboard";
      router.replace(destination);
      router.refresh();
    } catch (requestError) {
      setError(getApiError(requestError));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="relative grid min-h-dvh place-items-center overflow-hidden bg-dai-deep px-5 py-12 text-paper">
      <div
        aria-hidden
        className="pointer-events-none absolute -right-28 -top-36 h-[520px] w-[520px] rounded-full border border-paper/10"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -bottom-48 -left-40 h-[600px] w-[600px] rounded-full border border-paper/[0.07]"
      />
      <motion.section
        initial={reduce ? false : { opacity: 0, y: 22 }}
        animate={{ opacity: 1, y: 0 }}
        className="relative w-full max-w-[440px]"
      >
        <div className="mb-8 text-center">
          <span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl border border-paper/15 bg-paper/[0.05]">
            <ShieldCheck size={21} strokeWidth={1.5} />
          </span>
          <p className="mt-6 text-[10px] tracking-[0.25em] text-paper/38">
            NEXTSTOP OPERATIONS
          </p>
          <h1 className="mt-3 font-serif text-3xl">管理与数据核验</h1>
          <p className="mt-3 text-[12px] leading-6 text-paper/45">
            管理员会话与普通旅行房间完全独立，所有修改都会进入审计记录。
          </p>
        </div>
        <form
          onSubmit={submit}
          className="rounded-3xl border border-paper/10 bg-paper/[0.055] p-6 shadow-2xl backdrop-blur-xl md:p-8"
        >
          <label className="block">
            <span className="mb-2 block text-[12px] text-paper/55">管理员账号</span>
            <input
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              autoComplete="username"
              required
              className="w-full rounded-xl border border-paper/15 bg-paper/[0.06] px-4 py-3 text-[14px] text-paper outline-none transition-colors placeholder:text-paper/25 focus:border-paper/40"
              placeholder="输入账号"
            />
          </label>
          <label className="mt-5 block">
            <span className="mb-2 block text-[12px] text-paper/55">密码</span>
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              required
              className="w-full rounded-xl border border-paper/15 bg-paper/[0.06] px-4 py-3 text-[14px] text-paper outline-none transition-colors placeholder:text-paper/25 focus:border-paper/40"
              placeholder="输入密码"
            />
          </label>
          <button
            type="submit"
            disabled={submitting}
            className="mt-7 flex w-full items-center justify-center gap-2 rounded-full bg-seal px-6 py-3.5 text-[14px] text-paper transition-colors hover:bg-seal-deep disabled:opacity-55"
          >
            {submitting ? (
              <LoaderCircle size={15} className="animate-spin" />
            ) : (
              <KeyRound size={15} />
            )}
            {submitting ? "正在验证…" : "进入管理台"}
            {!submitting && <ArrowRight size={14} />}
          </button>
          <p
            role="status"
            aria-live="polite"
            className="mt-4 min-h-5 text-center text-[12px] text-[#FF9A86]"
          >
            {error}
          </p>
        </form>
      </motion.section>
    </main>
  );
}
