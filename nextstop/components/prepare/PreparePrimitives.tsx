import type { ReactNode } from "react";
import { Check, Clock3 } from "lucide-react";
import type {
  MemberConfirmation,
  ReadinessMember,
} from "@/lib/readiness-types";
import { avatarInitials } from "@/components/avatar/avatar-utils";

export function PaperPanel({
  children,
  className = "",
}: {
  children: ReactNode;
  className?: string;
}) {
  return (
    <section
      className={`rounded-[22px] border border-line bg-paper shadow-card ${className}`}
    >
      {children}
    </section>
  );
}

export function SectionHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string;
  title: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col gap-4 border-b border-line px-5 py-5 sm:flex-row sm:items-end sm:justify-between sm:px-7">
      <div>
        <p className="text-[10px] tracking-[0.22em] text-seal">{eyebrow}</p>
        <h2 className="mt-2 font-serif text-[22px] tracking-wide">{title}</h2>
        {description && (
          <p className="mt-1.5 max-w-2xl text-[12px] leading-6 text-ink-faint">
            {description}
          </p>
        )}
      </div>
      {action}
    </div>
  );
}

export function MemberFace({
  member,
  size = "md",
}: {
  member: ReadinessMember;
  size?: "sm" | "md";
}) {
  const sizeClass = size === "sm" ? "h-8 w-8 text-xs" : "h-11 w-11 text-sm";
  return (
    <span
      className={`inline-grid shrink-0 overflow-hidden rounded-full ring-2 ring-paper ${sizeClass}`}
      title={member.displayName}
    >
      {member.avatarUrl ? (
        <img
          src={member.avatarUrl}
          alt=""
          className="h-full w-full object-cover"
          referrerPolicy="no-referrer"
        />
      ) : (
        <span
          className="grid h-full w-full place-items-center font-serif text-paper"
          style={{ backgroundColor: member.color }}
        >
          {avatarInitials(member.displayName)}
        </span>
      )}
    </span>
  );
}

export function ConfirmationPair({
  members,
  confirmations,
}: {
  members: ReadinessMember[];
  confirmations: MemberConfirmation[];
}) {
  return (
    <div className="flex flex-wrap gap-2">
      {members.map((member) => {
        const confirmation = confirmations.find(
          (item) => item.memberId === member.id,
        );
        const confirmed = confirmation?.status === "CONFIRMED";
        return (
          <span
            key={member.id}
            className={`inline-flex items-center gap-2 rounded-full border px-2.5 py-1.5 text-[11px] ${
              confirmed
                ? "border-ok/20 bg-ok/[0.06] text-ok"
                : "border-line bg-paper text-ink-faint"
            }`}
          >
            <MemberFace member={member} size="sm" />
            {member.displayName}
            {confirmed ? <Check size={12} /> : <Clock3 size={12} />}
          </span>
        );
      })}
    </div>
  );
}

export function FieldLabel({
  label,
  hint,
  children,
}: {
  label: string;
  hint?: string;
  children: ReactNode;
}) {
  return (
    <label className="block">
      <span className="mb-2 flex items-baseline justify-between gap-4 text-[12px] text-ink-soft">
        {label}
        {hint && <span className="text-[10px] text-ink-faint">{hint}</span>}
      </span>
      {children}
    </label>
  );
}

export const inputClass =
  "w-full rounded-xl border border-line bg-paper px-3.5 py-3 text-[13px] text-ink outline-none transition-colors placeholder:text-ink-faint focus:border-dai disabled:bg-paper-dim disabled:text-ink-faint";
