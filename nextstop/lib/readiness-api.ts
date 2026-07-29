import { apiClient, requestData } from "@/lib/request";
import type {
  AnchorPrefillTicket,
  BookingAnchor,
  BookingAnchorInput,
  BookingAnchorStatus,
  PersonalConstraint,
  ReadinessTask,
  ReadinessTaskStatus,
  TripReadiness,
} from "@/lib/readiness-types";

export const readinessQueryKey = (code: string) =>
  ["room", normalizeCode(code), "readiness"] as const;

export interface DestinationChoiceInput {
  cityId: string;
  matchRound?: number | null;
  matchFingerprint?: string | null;
  confirmed: boolean;
  expectedRevision: number;
}

export interface PersonalConstraintInput {
  earliestStartTime?: string | null;
  latestEndTime?: string | null;
  walkingTolerance?: PersonalConstraint["walkingTolerance"];
  transportPreferences: string[];
  dietaryNeeds: string[];
  accessibilityNeeds: string[];
  notes?: string | null;
  expectedRevision: number;
}

export interface AnchorMutationInput extends BookingAnchorInput {
  status: BookingAnchorStatus;
  expectedRevision: number;
  expectedVersion?: number;
  prefillTicketId?: string;
  prefillProof?: string;
}

export interface TaskMutationInput {
  title: string;
  status: ReadinessTaskStatus;
  assigneeMemberId?: string | null;
  dueAt?: string | null;
  anchorId?: string | null;
  beforeId?: string | null;
  afterId?: string | null;
  expectedRevision: number;
  expectedVersion?: number;
}

export interface AvatarUploadResult {
  avatarUrl: string | null;
  avatarVersion?: string | null;
}

interface AvatarUploadPayload {
  avatarUrl?: string | null;
  url?: string | null;
  avatarVersion?: string | null;
  version?: string | number | null;
}

export const readinessApi = {
  get: (code: string) =>
    requestData<TripReadiness>({
      url: `/rooms/${normalizeCode(code)}/readiness`,
    }),

  chooseDestination: (code: string, input: DestinationChoiceInput) =>
    requestData<TripReadiness>({
      method: "PUT",
      url: `/rooms/${normalizeCode(code)}/destination-choice`,
      data: command(input),
    }),

  updateMyConstraints: (code: string, input: PersonalConstraintInput) =>
    requestData<TripReadiness>({
      method: "PATCH",
      url: `/rooms/${normalizeCode(code)}/readiness/profile`,
      data: command(input),
    }),

  prefillAnchor: (code: string, orderText: string) =>
    requestData<AnchorPrefillTicket>({
      method: "POST",
      url: `/rooms/${normalizeCode(code)}/readiness/prefill`,
      data: { orderText },
      timeout: 25_000,
    }),

  createAnchor: (code: string, input: AnchorMutationInput) =>
    requestData<TripReadiness>({
      method: "POST",
      url: `/rooms/${normalizeCode(code)}/readiness/anchors`,
      data: command(input),
    }),

  updateAnchor: (
    code: string,
    anchorId: string,
    input: AnchorMutationInput,
  ) =>
    requestData<TripReadiness>({
      method: "PATCH",
      url: `/rooms/${normalizeCode(code)}/readiness/anchors/${anchorId}`,
      data: command(input),
    }),

  deleteAnchor: (
    code: string,
    anchorId: string,
    input: {
      expectedRevision: number;
      expectedVersion: number;
    },
  ) =>
    requestData<TripReadiness>({
      method: "DELETE",
      url: `/rooms/${normalizeCode(code)}/readiness/anchors/${anchorId}`,
      data: command(input),
    }),

  createTask: (code: string, input: TaskMutationInput) =>
    requestData<TripReadiness>({
      method: "POST",
      url: `/rooms/${normalizeCode(code)}/readiness/tasks`,
      data: command(input),
    }),

  updateTask: (
    code: string,
    taskId: string,
    input: TaskMutationInput,
  ) =>
    requestData<TripReadiness>({
      method: "PATCH",
      url: `/rooms/${normalizeCode(code)}/readiness/tasks/${taskId}`,
      data: command(input),
    }),

  deleteTask: (
    code: string,
    taskId: string,
    input: {
      expectedRevision: number;
      expectedVersion: number;
    },
  ) =>
    requestData<TripReadiness>({
      method: "DELETE",
      url: `/rooms/${normalizeCode(code)}/readiness/tasks/${taskId}`,
      data: command(input),
    }),

  restoreTask: (
    code: string,
    taskId: string,
    input: { expectedRevision: number },
  ) =>
    requestData<TripReadiness>({
      method: "POST",
      url: `/rooms/${normalizeCode(code)}/readiness/tasks/${taskId}/restore`,
      data: command(input),
    }),

  approveItinerary: (
    code: string,
    draftId: string,
    input: {
      approved: boolean;
      expectedRevision: number;
      draftVersion?: number | null;
      planningFactsHash?: string | null;
    },
  ) =>
    requestData<TripReadiness>({
      method: "PUT",
      url: `/rooms/${normalizeCode(code)}/itineraries/${draftId}/approval`,
      data: command(input),
    }),

  downloadCalendar: async (code: string): Promise<Blob> => {
    const response = await apiClient.get<Blob>(
      `/rooms/${normalizeCode(code)}/readiness/calendar.ics`,
      { responseType: "blob" },
    );
    return response.data;
  },

  uploadAvatar: (code: string, body: FormData) =>
    requestData<AvatarUploadPayload>({
      method: "PUT",
      url: `/rooms/${normalizeCode(code)}/members/me/avatar`,
      data: body,
      timeout: 25_000,
    }).then(
      (payload): AvatarUploadResult => ({
        avatarUrl: payload.avatarUrl ?? payload.url ?? null,
        avatarVersion:
          payload.avatarVersion ??
          (payload.version == null ? null : String(payload.version)),
      }),
    ),

  deleteAvatar: (code: string) =>
    requestData<void>({
      method: "DELETE",
      url: `/rooms/${normalizeCode(code)}/members/me/avatar`,
    }),
};

function normalizeCode(code: string) {
  return code.trim().toUpperCase();
}

function command<T extends object>(input: T) {
  return {
    ...input,
    commandId: commandId(),
  };
}

function commandId() {
  if (typeof globalThis.crypto?.randomUUID === "function") {
    return globalThis.crypto.randomUUID();
  }
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (token) => {
    const random = Math.floor(Math.random() * 16);
    const value = token === "x" ? random : (random & 0x3) | 0x8;
    return value.toString(16);
  });
}
