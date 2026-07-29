export type ReadinessConfirmationStatus =
  | "PENDING"
  | "CONFIRMED"
  | "SUPERSEDED";

export type BookingAnchorKind =
  | "TRANSPORT"
  | "LODGING"
  | "RESERVATION"
  | "OTHER";

export type BookingAnchorSource = "MANUAL" | "PREFILL";

export type BookingAnchorStatus = "PLANNED" | "CONFIRMED" | "CANCELLED";

export type PrefillStatus = "PENDING" | "READY" | "FAILED" | "EXPIRED";

export type WalkingTolerance = "LIGHT" | "MODERATE" | "LONG";

export type ReadinessTaskStatus =
  | "OPEN"
  | "IN_PROGRESS"
  | "DONE"
  | "WAIVED";

export interface ReadinessMember {
  id: string;
  displayName: string;
  color: string;
  avatarUrl?: string | null;
  isCurrent: boolean;
}

export interface MemberConfirmation {
  memberId: string;
  status: ReadinessConfirmationStatus;
  confirmedAt?: string | null;
}

export interface DestinationChoice {
  cityId: string | null;
  cityName: string | null;
  revision: number;
  matchRound?: number | null;
  matchFingerprint?: string | null;
  finalized: boolean;
  confirmations: MemberConfirmation[];
}

export interface PersonalConstraint {
  memberId: string;
  earliestStartTime?: string | null;
  latestEndTime?: string | null;
  walkingTolerance?: WalkingTolerance | null;
  transportPreferences: string[];
  dietaryNeeds: string[];
  accessibilityNeeds: string[];
  notes?: string | null;
  updatedAt?: string | null;
}

export interface BookingAnchorInput {
  kind: BookingAnchorKind;
  title: string;
  startsAt?: string | null;
  endsAt?: string | null;
  location?: string | null;
  reference?: string | null;
  remindAt?: string | null;
  notes?: string | null;
  details?: Record<string, string | number | boolean | null>;
}

export interface BookingAnchor extends BookingAnchorInput {
  id: string;
  source: BookingAnchorSource;
  status: BookingAnchorStatus;
  createdByMemberId: string;
  updatedByMemberId: string;
  version: number;
  updatedAt: string;
}

export interface ReadinessTask {
  id: string;
  title: string;
  status: ReadinessTaskStatus;
  assigneeMemberId?: string | null;
  dueAt?: string | null;
  anchorId?: string | null;
  position: number;
  version: number;
  updatedByMemberId?: string | null;
}

export interface ItineraryApproval {
  draftId: string;
  draftTitle?: string | null;
  draftVersion?: number | null;
  planningFactsHash?: string | null;
  confirmations: MemberConfirmation[];
  approved: boolean;
  stale: boolean;
}

export interface TripReadiness {
  roomCode: string;
  revision: number;
  planningInputVersion?: number;
  factsHash?: string | null;
  members: ReadinessMember[];
  destination: DestinationChoice;
  constraints: PersonalConstraint[];
  anchors: BookingAnchor[];
  tasks: ReadinessTask[];
  itineraryApproval?: ItineraryApproval | null;
  calendarUrl?: string | null;
}

export interface ReadinessSummary {
  completedSteps: number;
  totalSteps: number;
  score: number;
  pendingTasks: number;
  upcomingAnchors: number;
  destinationReady: boolean;
}

export interface AnchorPrefillTicket {
  id: string;
  status: PrefillStatus;
  input?: BookingAnchorInput | null;
  confidence?: number | null;
  warnings: string[];
  proof?: string | null;
  error?: string | null;
}

export function sortBookingAnchors(
  anchors: readonly BookingAnchor[],
): BookingAnchor[] {
  return [...anchors].sort((left, right) => {
    const leftTime = parseTimestamp(left.startsAt);
    const rightTime = parseTimestamp(right.startsAt);
    if (leftTime !== rightTime) return leftTime - rightTime;
    return left.title.localeCompare(right.title, "zh-CN");
  });
}

export function confirmedBookingAnchors(
  anchors: readonly BookingAnchor[],
): BookingAnchor[] {
  return sortBookingAnchors(
    anchors.filter((anchor) => anchor.status === "CONFIRMED"),
  );
}

export function isTaskResolved(status: ReadinessTaskStatus): boolean {
  return status === "DONE" || status === "WAIVED";
}

export function deriveReadinessSummary(
  readiness: TripReadiness,
  nowIso = new Date().toISOString(),
): ReadinessSummary {
  const memberIds = new Set(readiness.members.map((member) => member.id));
  const constrainedMembers = new Set(
    readiness.constraints
      .map((constraint) => constraint.memberId)
      .filter((memberId) => memberIds.has(memberId)),
  );
  const pendingTasks = readiness.tasks.filter(
    (task) => !isTaskResolved(task.status),
  ).length;
  const now = parseTimestamp(nowIso);
  const dueSoon = now + 7 * 24 * 60 * 60 * 1_000;
  const upcomingAnchors = readiness.anchors.filter((anchor) => {
    const startsAt = parseTimestamp(anchor.startsAt);
    return (
      anchor.status !== "CANCELLED" &&
      Number.isFinite(startsAt) &&
      startsAt >= now &&
      startsAt <= dueSoon
    );
  }).length;
  const steps = [
    readiness.destination.finalized,
    memberIds.size > 0 && constrainedMembers.size === memberIds.size,
    confirmedBookingAnchors(readiness.anchors).length > 0,
    readiness.tasks.length > 0 && pendingTasks === 0,
  ];
  const completedSteps = steps.filter(Boolean).length;

  return {
    completedSteps,
    totalSteps: steps.length,
    score: Math.round((completedSteps / steps.length) * 100),
    pendingTasks,
    upcomingAnchors,
    destinationReady: readiness.destination.finalized,
  };
}

function parseTimestamp(value?: string | null): number {
  if (!value) return Number.POSITIVE_INFINITY;
  const timestamp = new Date(value).getTime();
  return Number.isFinite(timestamp) ? timestamp : Number.POSITIVE_INFINITY;
}

// Compile-time seam specification. The functions are intentionally implemented
// in the next TDD step; these calls keep their public behavior checked by tsc.
if (false) {
  const typecheckReadiness = null as unknown as TripReadiness;
  const typecheckSummary: ReadinessSummary = deriveReadinessSummary(
    typecheckReadiness,
    "2026-08-01T00:00:00.000Z",
  );
  const typecheckAnchors: BookingAnchor[] = sortBookingAnchors(
    typecheckReadiness.anchors,
  );
  void typecheckSummary;
  void typecheckAnchors;
}
