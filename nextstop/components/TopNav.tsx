"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { motion } from "framer-motion";
import { ArrowUpRight, Map, Settings2 } from "lucide-react";

export default function TopNav() {
  const pathname = usePathname();
  if (pathname.startsWith("/admin")) return null;

  const parts = pathname.split("/").filter(Boolean);
  const roomCode = parts[0] === "room" ? parts[1]?.toUpperCase() : null;
  const dark = pathname.endsWith("/match");
  const roomEntry =
    pathname === "/start" ||
    (Boolean(roomCode) &&
      (parts.length === 2 || parts[2] === "preferences"));

  const nav = roomCode
    ? [
        { href: `/room/${roomCode}`, label: "共同空间", exact: true },
        { href: `/room/${roomCode}/explore`, label: "探索", exact: false },
        { href: `/room/${roomCode}/match`, label: "匹配", exact: true },
        { href: `/room/${roomCode}/plan`, label: "行程", exact: true },
      ]
    : [
        { href: "/", label: "首页", exact: true },
        { href: "/start", label: "创建旅行", exact: true },
      ];

  return (
    <header
      className={`sticky top-0 z-40 h-16 border-b backdrop-blur-xl ${
        dark
          ? "border-paper/10 bg-dai-deep/95 text-paper"
          : "border-line bg-paper/95 text-ink"
      }`}
    >
      <div className="mx-auto flex h-full max-w-[1520px] items-center justify-between px-5 md:px-8">
        <Link href={roomCode ? `/room/${roomCode}` : "/"} className="flex items-center gap-1.5">
          <span className="font-serif text-xl tracking-wide">下一站</span>
          <ArrowUpRight size={16} strokeWidth={1.75} className="text-seal" />
        </Link>

        <nav
          className={`items-center gap-5 md:gap-8 ${
            roomEntry ? "hidden md:flex" : "flex"
          }`}
          aria-label="主导航"
        >
          {nav.map((item) => {
            const active = item.exact
              ? pathname === item.href
              : pathname.startsWith(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`relative py-2 text-[15px] transition-colors ${
                  active
                    ? dark
                      ? "text-paper"
                      : "text-ink"
                    : dark
                      ? "text-paper/50 hover:text-paper/80"
                      : "text-ink-soft hover:text-ink"
                }`}
              >
                {item.label}
                {active && (
                  <motion.span
                    layoutId="nav-underline"
                    className="absolute inset-x-0 -bottom-[1px] h-[2px] rounded-full bg-seal"
                    transition={{ type: "spring", stiffness: 500, damping: 40 }}
                  />
                )}
              </Link>
            );
          })}
        </nav>

        {roomCode ? (
          <span className="hidden items-center gap-2 text-[13px] text-ink-faint sm:inline-flex">
            <Map size={14} strokeWidth={1.75} />
            房间 {roomCode}
          </span>
        ) : (
          <Link
            href="/admin/dashboard"
            className="inline-flex items-center gap-1.5 rounded-full border border-line px-3 py-1.5 text-[13px] text-ink-soft transition-colors hover:border-ink-faint"
          >
            <Settings2 size={14} strokeWidth={1.75} />
            管理台
          </Link>
        )}
      </div>
    </header>
  );
}
