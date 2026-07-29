"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { ArrowUpRight, Settings2 } from "lucide-react";
import RoomAvatar from "@/components/room/RoomAvatar";
import { useRoom } from "@/hooks/useRoom";
import { useRoomEvents } from "@/hooks/useRoomEvents";
import {
  readinessApi,
  readinessQueryKey,
} from "@/lib/readiness-api";
import { deriveReadinessSummary } from "@/lib/readiness-types";

export default function TopNav() {
  const pathname = usePathname();
  const parts = pathname.split("/").filter(Boolean);
  const roomCode = parts[0] === "room" ? parts[1]?.toUpperCase() : null;
  const { room } = useRoom(roomCode ?? "", Boolean(roomCode));
  const joinedRoom = Boolean(room?.currentMemberId);
  useRoomEvents(joinedRoom ? roomCode : null);
  const readiness = useQuery({
    queryKey: readinessQueryKey(roomCode ?? ""),
    queryFn: () => readinessApi.get(roomCode!),
    enabled: Boolean(roomCode && joinedRoom),
    refetchInterval: 10_000,
    retry: false,
  });
  if (pathname.startsWith("/admin")) return null;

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
        {
          href: `/room/${roomCode}/prepare`,
          label: "准备",
          exact: true,
          badge: readiness.data
            ? deriveReadinessSummary(readiness.data).pendingTasks
            : 0,
        },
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
        <Link
          href={roomCode ? `/room/${roomCode}` : "/"}
          className="flex shrink-0 items-center gap-1.5"
        >
          <span className="font-serif text-xl tracking-wide">下一站</span>
          <ArrowUpRight size={16} strokeWidth={1.75} className="text-seal" />
        </Link>

        <nav
          className={`min-w-0 items-center gap-3 md:gap-7 ${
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
                className={`relative whitespace-nowrap py-2 text-[13px] transition-colors md:text-[15px] ${
                  active
                    ? dark
                      ? "text-paper"
                      : "text-ink"
                    : dark
                      ? "text-paper/50 hover:text-paper/80"
                      : "text-ink-soft hover:text-ink"
                }`}
              >
                <span className="inline-flex items-center gap-1">
                  {item.label}
                  {"badge" in item && Boolean(item.badge) && (
                    <span
                      className={`inline-flex h-4 min-w-4 items-center justify-center rounded-full px-1 text-[9px] ${
                        dark
                          ? "bg-paper/15 text-paper"
                          : "bg-seal/10 text-seal"
                      }`}
                    >
                      {item.badge}
                    </span>
                  )}
                </span>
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
          <Link
            href={`/room/${roomCode}`}
            className={`hidden shrink-0 items-center gap-2 rounded-full border py-1 pl-1 pr-3 sm:inline-flex ${
              dark
                ? "border-paper/15 text-paper/55"
                : "border-line text-ink-faint"
            }`}
            aria-label={`房间 ${roomCode}，查看成员`}
          >
            <span className="flex -space-x-1.5">
              {room?.members.map((member) => (
                <RoomAvatar
                  key={member.id}
                  member={member}
                  size="sm"
                  ring
                />
              ))}
            </span>
            <span className="text-[11px] tracking-[0.08em]">{roomCode}</span>
          </Link>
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
