"use client";

import type { ReactNode } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  Bot,
  BriefcaseBusiness,
  Building2,
  ChevronRight,
  CircleGauge,
  ClipboardCheck,
  Database,
  LogOut,
  MapPinned,
  Settings2,
} from "lucide-react";
import { adminApi } from "@/lib/travel-api";

const navigation = [
  { href: "/admin/dashboard", label: "总览", icon: CircleGauge },
  { href: "/admin/cities", label: "城市目录", icon: Building2 },
  { href: "/admin/places", label: "景点与体验", icon: MapPinned },
  { href: "/admin/reviews", label: "内容审核", icon: ClipboardCheck },
  { href: "/admin/jobs", label: "同步任务", icon: BriefcaseBusiness },
  { href: "/admin/ai-runs", label: "AI 运行", icon: Bot },
  { href: "/admin/settings", label: "数据源设置", icon: Settings2 },
];

export default function AdminShell({
  title,
  description,
  eyebrow,
  actions,
  children,
}: {
  title: string;
  description?: string;
  eyebrow?: string;
  actions?: ReactNode;
  children: ReactNode;
}) {
  const pathname = usePathname();

  const logout = async () => {
    try {
      await adminApi.logout();
    } finally {
      window.location.assign("/admin/login");
    }
  };

  return (
    <div className="min-h-dvh bg-[#F2F4F0] text-ink">
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 border-r border-[#DCE1DA] bg-dai-deep text-paper lg:block">
        <div className="flex h-20 items-center gap-3 border-b border-paper/10 px-7">
          <span className="grid h-9 w-9 place-items-center rounded-xl bg-seal text-paper">
            <Database size={17} />
          </span>
          <div>
            <p className="font-serif text-lg tracking-wide">下一站</p>
            <p className="text-[10px] tracking-[0.2em] text-paper/40">
              OPERATIONS
            </p>
          </div>
        </div>
        <nav className="space-y-1 px-4 py-6" aria-label="管理台导航">
          {navigation.map(({ href, label, icon: Icon }) => {
            const active = pathname === href;
            return (
              <Link
                key={href}
                href={href}
                className={`group flex items-center gap-3 rounded-xl px-4 py-3 text-[13px] transition-colors ${
                  active
                    ? "bg-paper text-dai-deep"
                    : "text-paper/58 hover:bg-paper/[0.07] hover:text-paper"
                }`}
              >
                <Icon size={16} strokeWidth={1.7} />
                <span className="flex-1">{label}</span>
                <ChevronRight
                  size={13}
                  className={`transition-transform group-hover:translate-x-0.5 ${
                    active ? "text-seal" : "opacity-30"
                  }`}
                />
              </Link>
            );
          })}
        </nav>
        <div className="absolute inset-x-4 bottom-5">
          <button
            type="button"
            onClick={() => void logout()}
            className="flex w-full items-center gap-3 rounded-xl px-4 py-3 text-[12px] text-paper/45 transition-colors hover:bg-paper/[0.07] hover:text-paper"
          >
            <LogOut size={15} />
            退出管理台
          </button>
        </div>
      </aside>

      <div className="lg:pl-64">
        <div className="border-b border-[#DCE1DA] bg-paper/90 px-5 backdrop-blur-xl md:px-8 lg:hidden">
          <div className="scrollbar-none flex h-16 items-center gap-2 overflow-x-auto">
            {navigation.map(({ href, label }) => (
              <Link
                key={href}
                href={href}
                className={`shrink-0 rounded-full px-3 py-1.5 text-[12px] ${
                  pathname === href
                    ? "bg-dai text-paper"
                    : "text-ink-faint"
                }`}
              >
                {label}
              </Link>
            ))}
          </div>
        </div>
        <header className="border-b border-[#DCE1DA] bg-paper px-5 py-8 md:px-8 lg:px-10 lg:py-10">
          <div className="mx-auto flex max-w-[1440px] flex-col gap-5 md:flex-row md:items-end md:justify-between">
            <div>
              <p className="text-[10px] tracking-[0.22em] text-ink-faint">
                {eyebrow ?? "NEXTSTOP CONTROL"}
              </p>
              <h1 className="mt-2 font-serif text-3xl tracking-wide">{title}</h1>
              {description && (
                <p className="mt-2 max-w-2xl text-[13px] leading-6 text-ink-faint">
                  {description}
                </p>
              )}
            </div>
            {actions}
          </div>
        </header>
        <main className="mx-auto max-w-[1504px] p-5 md:p-8 lg:p-10">
          {children}
        </main>
      </div>
    </div>
  );
}
