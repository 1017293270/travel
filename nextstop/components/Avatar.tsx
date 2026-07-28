import type { Traveler } from "@/lib/data";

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
  traveler: Pick<Traveler, "name" | "color">;
  size?: keyof typeof SIZES;
  ring?: boolean;
}) {
  return (
    <span
      className={`inline-flex shrink-0 select-none items-center justify-center rounded-full font-[430] text-paper ${SIZES[size]} ${
        ring ? "ring-2 ring-paper" : ""
      }`}
      style={{ backgroundColor: traveler.color }}
      aria-label={traveler.name}
      title={traveler.name}
    >
      {/^[\x20-\x7e]/.test(traveler.name)
        ? traveler.name.slice(0, 2)
        : traveler.name.charAt(0)}
    </span>
  );
}
