"use client";

import type { Traveler } from "@/lib/data";
import { useEffect, useState } from "react";

const SIZES = {
  xs: "h-5 w-5 text-[10px]",
  sm: "h-7 w-7 text-xs",
  md: "h-10 w-10 text-sm",
  lg: "h-14 w-14 text-lg",
} as const;

export default function Avatar({
  traveler,
  size = "md",
  ring = false,
}: {
  traveler: Pick<Traveler, "name" | "color"> & {
    imageUrl?: string | null;
  };
  size?: keyof typeof SIZES;
  ring?: boolean;
}) {
  const [imageFailed, setImageFailed] = useState(false);

  useEffect(() => {
    setImageFailed(false);
  }, [traveler.imageUrl]);

  return (
    <span
      className={`relative inline-flex shrink-0 select-none items-center justify-center overflow-hidden rounded-full font-[430] text-paper ${SIZES[size]} ${
        ring ? "ring-2 ring-paper" : ""
      }`}
      style={{ backgroundColor: traveler.color }}
      aria-label={traveler.name}
      title={traveler.name}
    >
      {traveler.imageUrl && !imageFailed ? (
        // Avatar URLs are authorized, same-origin resources. A regular img
        // preserves cookies and lets the fallback render if the asset vanished.
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={traveler.imageUrl}
          alt=""
          className="absolute inset-0 h-full w-full object-cover"
          onError={() => setImageFailed(true)}
        />
      ) : (
        /^[\x20-\x7e]/.test(traveler.name)
          ? traveler.name.slice(0, 2)
          : traveler.name.charAt(0)
      )}
    </span>
  );
}
