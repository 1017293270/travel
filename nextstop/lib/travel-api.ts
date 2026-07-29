import type {
  AiJob,
  City,
  ContentStatus,
  Itinerary,
  MatchItem,
  MatchResponse,
  Place,
  Province,
  ProviderStatus,
  VoteState,
  VoteValue,
} from "./api-types";
import { requestData, requestList } from "./request";
import type { Room } from "./room-types";

type JsonRecord = Record<string, unknown>;

const FRONTEND_VOTE: Record<string, VoteValue> = {
  WANT: "WANT",
  CONSIDER: "MAYBE",
  MAYBE: "MAYBE",
  AVOID: "NO",
  NO: "NO",
};

export const queryKeys = {
  room: (code: string) => ["room", code] as const,
  votes: (code: string) => ["room", code, "votes"] as const,
  provinces: ["catalog", "provinces"] as const,
  cities: (provinceId?: string, q?: string) =>
    ["catalog", "cities", provinceId ?? "", q ?? ""] as const,
  city: (id: string) => ["catalog", "city", id] as const,
  places: (cityId: string, category?: string) =>
    ["catalog", "places", cityId, category ?? ""] as const,
  place: (id: string) => ["catalog", "place", id] as const,
  match: (code: string) => ["room", code, "match"] as const,
  itineraries: (code: string) => ["room", code, "itineraries"] as const,
  aiJob: (id: string) => ["ai-job", id] as const,
  weather: (cityId: string) => ["catalog", "weather", cityId] as const,
  admin: (resource: string) => ["admin", resource] as const,
};

export const roomApi = {
  create: (input: {
    name: string;
    startDate: string;
    endDate: string;
    budget: number;
    displayName: string;
    departureCity: string;
  }) =>
    requestData<Room>({
      method: "POST",
      url: "/rooms",
      data: input,
    }),
  get: (code: string) =>
    requestData<Room>({ url: `/rooms/${code.toUpperCase()}` }),
  join: (
    code: string,
    input: { displayName: string; departureCity: string },
  ) =>
    requestData<Room>({
      method: "POST",
      url: `/rooms/${code.toUpperCase()}/join`,
      data: input,
    }),
  preferences: (
    code: string,
    input: { pace: string; interests: string[] },
  ) =>
    requestData<Room>({
      method: "PUT",
      url: `/rooms/${code.toUpperCase()}/preferences`,
      data: { ...input, pace: input.pace.toUpperCase() },
    }),
  updateMe: (code: string, displayName: string) =>
    requestData<Room>({
      method: "PATCH",
      url: `/rooms/${code.toUpperCase()}/members/me`,
      data: { displayName },
    }),
  voteState: (code: string) =>
    requestData<JsonRecord>({ url: `/rooms/${code}/votes` }).then(
      normalizeVoteState,
    ),
  vote: (code: string, cityId: string, value: VoteValue) =>
    requestData<JsonRecord>({
      method: "PUT",
      url: `/rooms/${code}/votes/${cityId}`,
      data: { value },
    }).then(normalizeVoteState),
  removeVote: (code: string, cityId: string) =>
    requestData<JsonRecord>({
      method: "DELETE",
      url: `/rooms/${code}/votes/${cityId}`,
    }).then(normalizeVoteState),
  submitVotes: (code: string) =>
    requestData<JsonRecord>({
      method: "POST",
      url: `/rooms/${code}/vote-submission`,
    }).then(normalizeVoteState),
  withdrawVotes: (code: string) =>
    requestData<JsonRecord>({
      method: "DELETE",
      url: `/rooms/${code}/vote-submission`,
    }).then(normalizeVoteState),
  match: (code: string) =>
    requestData<JsonRecord>({ url: `/rooms/${code}/match` }).then(
      normalizeMatch,
    ),
  itineraries: (code: string) =>
    requestList<Itinerary>({ url: `/rooms/${code}/itineraries` }).then(
      ({ items }) => items.map(normalizeItinerary),
    ),
  generateItinerary: (code: string, cityId?: string) =>
    requestData<JsonRecord>({
      method: "POST",
      url: `/rooms/${code}/itinerary-generations`,
      data: cityId ? { cityId } : {},
      timeout: 20_000,
    }).then(normalizeAiJob),
};

export const catalogApi = {
  provinces: () =>
    requestList<JsonRecord>({ url: "/catalog/provinces" }).then(({ items }) =>
      items.map(normalizeProvince),
    ),
  cities: (provinceId?: string, q?: string) =>
    requestList<JsonRecord>({
      url: "/catalog/cities",
      params: {
        ...(provinceId ? { provinceId } : {}),
        ...(q ? { q } : {}),
        size: 100,
      },
    }).then(({ items }) => items.map(normalizeCity)),
  city: (id: string) =>
    requestData<JsonRecord>({ url: `/catalog/cities/${id}` }).then(
      normalizeCity,
    ),
  places: (cityId: string, category?: string) =>
    requestList<JsonRecord>({
      url: `/catalog/cities/${cityId}/places`,
      params: {
        ...(category ? { category } : {}),
        size: 100,
      },
    }).then(({ items, refreshStatus }) => ({
      items: items.map(normalizePlace),
      refreshStatus,
    })),
  place: (id: string) =>
    requestData<JsonRecord>({ url: `/catalog/places/${id}` }).then(
      normalizePlace,
    ),
  weather: (cityId: string) =>
    requestData<CityWeather>({
      url: `/catalog/cities/${cityId}/weather`,
    }),
  refreshPlace: (id: string) =>
    requestData<unknown>({
      method: "POST",
      url: `/catalog/places/${id}/refresh`,
      timeout: 20_000,
    }),
};

export interface CityWeather {
  provider: "QWEATHER";
  cityId: string;
  current: {
    text?: string | null;
    temperature?: number | null;
    feelsLike?: number | null;
    humidity?: number | null;
    windDirection?: string | null;
    windScale?: string | null;
    observedAt?: string | null;
    updatedAt?: string | null;
    sourceUrl?: string | null;
  };
  forecast: {
    days: Array<{
      date: string;
      textDay?: string | null;
      textNight?: string | null;
      minimumTemperature?: number | null;
      maximumTemperature?: number | null;
      precipitation?: string | null;
    }>;
    updatedAt?: string | null;
    sourceUrl?: string | null;
  };
}

export const aiApi = {
  job: (id: string) =>
    requestData<JsonRecord>({ url: `/ai/jobs/${id}` }).then(normalizeAiJob),
};

export interface TrustedDomain {
  id: string;
  domain: string;
  cityId?: string | null;
  enabled: boolean;
}

export const adminApi = {
  login: (username: string, password: string) =>
    requestData<{ username: string; role: string }>({
      method: "POST",
      url: "/admin/login",
      data: { username, password },
    }),
  logout: () => requestData<void>({ method: "POST", url: "/admin/logout" }),
  list: <T>(resource: string, params?: Record<string, unknown>) =>
    requestList<T>({ url: `/admin/${resource}`, params }).then(
      ({ items, page }) => ({
        items,
        total: page?.total,
        nextCursor: page?.nextCursor,
        hasNext: page?.hasNext ?? false,
      }),
    ),
  dashboard: () =>
    requestData<{
      counts?: Record<string, number>;
      providers?: ProviderStatus[];
      recentJobs?: Record<string, unknown>[];
    }>({ url: "/admin/dashboard" }),
  providers: () =>
    requestList<ProviderStatus>({ url: "/admin/providers" }).then(
      ({ items }) => items,
    ),
  settings: () =>
    requestList<TrustedDomain>({ url: "/admin/settings" }).then(
      ({ items }) => items,
    ),
  addTrustedDomain: (domain: string, cityId?: string) =>
    requestData<TrustedDomain>({
      method: "POST",
      url: "/admin/settings/trusted-domains",
      data: { domain, ...(cityId ? { cityId } : {}) },
    }),
  retryJob: (id: string) =>
    requestData<unknown>({
      method: "POST",
      url: `/admin/jobs/${id}/retry`,
    }),
  review: (id: string, status: "PUBLISHED" | "DISABLED" | "NEEDS_REVIEW") =>
    requestData<unknown>({
      method: "PATCH",
      url: `/admin/reviews/${id}`,
      data: { status },
    }),
  refresh: (resource: "cities" | "places", id: string) =>
    requestData<unknown>({
      method: "POST",
      url: `/admin/${resource}/${id}/refresh`,
      timeout: 20_000,
    }),
  verifyPlace: (id: string) =>
    requestData<unknown>({
      method: "POST",
      url: `/admin/places/${id}/verify`,
      timeout: 20_000,
    }),
  refreshNationalCatalog: () =>
    requestData<unknown>({
      method: "POST",
      url: "/admin/catalog/refresh",
      timeout: 20_000,
    }),
};

function normalizeProvince(raw: JsonRecord): Province {
  return {
    id: String(raw.id),
    adcode: optionalString(raw.adcode),
    name: String(raw.name ?? ""),
    shortName: optionalString(raw.shortName),
    intro: optionalString(raw.intro ?? raw.description),
    cityCount: optionalNumber(raw.cityCount),
    source: optionalString(raw.source) ?? "全国行政区划目录",
    fetchedAt: optionalString(raw.fetchedAt ?? raw.updatedAt),
    stale: Boolean(raw.stale ?? false),
  };
}

function normalizeCity(raw: JsonRecord): City {
  return {
    id: String(raw.id),
    provinceId: optionalString(raw.provinceId),
    provinceName: optionalString(raw.provinceName),
    adcode: optionalString(raw.adcode),
    name: String(raw.name ?? ""),
    pinyin: optionalString(raw.pinyin),
    tagline: optionalString(raw.tagline),
    summary: optionalString(raw.summary ?? raw.description),
    imageUrl: optionalString(raw.imageUrl),
    bestSeason: optionalString(raw.bestSeason ?? raw.recommendedSeasons),
    recommendedDays: optionalString(raw.recommendedDays),
    budgetText: optionalString(raw.budgetText),
    longitude: optionalNumber(raw.longitude),
    latitude: optionalNumber(raw.latitude),
    tags: stringArray(raw.tags),
    placeCount: optionalNumber(raw.placeCount),
    source: optionalString(raw.source) ?? "全国行政区划目录",
    sourceUrl: optionalString(raw.sourceUrl),
    fetchedAt: optionalString(raw.fetchedAt ?? raw.updatedAt),
    expiresAt: optionalString(raw.expiresAt),
    stale: Boolean(raw.stale ?? false),
    contentStatus: normalizeStatus(raw.contentStatus ?? raw.status),
  };
}

function normalizePlace(raw: JsonRecord): Place {
  const rawPhotos = Array.isArray(raw.photos) ? raw.photos : [];
  const latestVerification = normalizeLatestVerification(raw.latestVerification);
  return {
    id: String(raw.id),
    cityId: optionalString(raw.cityId),
    provider: optionalString(raw.provider),
    providerPlaceId: optionalString(raw.providerPlaceId),
    name: String(raw.name ?? ""),
    category: String(raw.category ?? "ATTRACTION"),
    address: optionalString(raw.address),
    longitude: optionalNumber(raw.longitude),
    latitude: optionalNumber(raw.latitude),
    rating: nullableNumber(raw.rating),
    openingHours: optionalString(raw.openingHours ?? raw.businessHours),
    ticketPrice: nullableNumber(raw.ticketPrice),
    priceText: optionalString(raw.priceText),
    suggestedDurationMinutes: nullableNumber(raw.suggestedDurationMinutes),
    description: optionalString(raw.description ?? raw.summary),
    officialUrl: optionalString(raw.officialUrl),
    reservationNotice: optionalString(raw.reservationNotice),
    photos: rawPhotos
      .map((photo): NonNullable<Place["photos"]>[number] | null => {
        if (typeof photo === "string") return { url: photo };
        if (!isRecord(photo) || !photo.url) return null;
        return {
          id: optionalString(photo.id),
          url: String(photo.url),
          source: optionalString(photo.source),
        };
      })
      .filter((photo): photo is NonNullable<typeof photo> => Boolean(photo)),
    source: optionalString(raw.source ?? raw.provider),
    sourceUrl: optionalString(raw.sourceUrl),
    fetchedAt: optionalString(raw.fetchedAt ?? raw.updatedAt),
    expiresAt: optionalString(raw.expiresAt),
    confidence: nullableNumber(raw.confidence),
    stale: Boolean(raw.stale ?? false),
    contentStatus: normalizeStatus(raw.contentStatus ?? raw.status),
    latestVerification,
  };
}

function normalizeLatestVerification(
  raw: unknown,
): Place["latestVerification"] {
  if (!isRecord(raw)) return null;
  const verifiedAt = optionalString(raw.verifiedAt);
  if (!verifiedAt) return null;
  const rawCitations = Array.isArray(raw.citations) ? raw.citations : [];
  const citations = rawCitations.flatMap((item) => {
    if (!isRecord(item)) return [];
    const url = optionalString(item.url);
    if (!url || !isSafeHttpUrl(url)) return [];
    return [
      {
        title: optionalString(item.title) ?? "来源",
        url,
        observedAt: optionalString(item.observedAt),
      },
    ];
  });
  return {
    summary: optionalString(raw.summary),
    status: normalizeStatus(raw.status) ?? "NEEDS_REVIEW",
    citations,
    verifiedAt,
    requestId: optionalString(raw.requestId),
  };
}

function normalizeVoteState(raw: JsonRecord): VoteState {
  const rawVotes = Array.isArray(raw.votes)
    ? raw.votes
    : Array.isArray(raw.ownVotes)
      ? raw.ownVotes
      : [];
  const votes = rawVotes.flatMap((item) => {
    if (!isRecord(item) || !item.cityId) return [];
    const value = FRONTEND_VOTE[String(item.value ?? item.preference)];
    return value ? [{ cityId: String(item.cityId), value }] : [];
  });
  const submitted = Boolean(raw.submitted ?? false);
  const submittedMemberCount =
    optionalNumber(raw.submittedMemberCount) ?? (submitted ? 1 : 0);
  return {
    round: optionalNumber(raw.round ?? raw.voteRound),
    submitted,
    submittedMemberCount,
    partnerSubmitted: submittedMemberCount - (submitted ? 1 : 0) > 0,
    revealed: Boolean(raw.revealed ?? false),
    positiveCount: votes.filter(
      (vote) => vote.value === "WANT" || vote.value === "MAYBE",
    ).length,
    votes,
  };
}

function normalizeMatch(raw: JsonRecord): MatchResponse {
  const ranked = Array.isArray(raw.results)
    ? raw.results
    : Array.isArray(raw.rankedCities)
      ? raw.rankedCities
      : [];
  const results = ranked.flatMap((item, index): MatchItem[] => {
    if (!isRecord(item) || !item.cityId) return [];
    const cityId = String(item.cityId);
    const cityName = optionalString(item.cityName ?? item.name);
    return [
      {
        cityId,
        city: isRecord(item.city)
          ? normalizeCity(item.city)
          : cityName
            ? { id: cityId, name: cityName }
            : undefined,
        score: optionalNumber(item.score),
        rank: optionalNumber(item.rank) ?? index + 1,
        reasons:
          stringArray(item.reasons).length > 0
            ? stringArray(item.reasons)
            : stringArray(item.evidence),
        explanation: optionalString(item.explanation),
        fit: isRecord(item.fit)
          ? {
              pace: optionalString(item.fit.pace),
              budget: optionalString(item.fit.budget),
              season: optionalString(item.fit.season),
            }
          : undefined,
      },
    ];
  });
  const status = optionalString(raw.status)?.toLowerCase();
  const revealed = Boolean(raw.revealed ?? status === "revealed");
  return {
    revealed,
    results,
    round: optionalNumber(raw.round ?? raw.voteRound),
    matchFingerprint: optionalString(raw.matchFingerprint),
    submittedByMe:
      typeof raw.submittedByMe === "boolean" ? raw.submittedByMe : undefined,
    partnerSubmitted:
      typeof raw.partnerSubmitted === "boolean"
        ? raw.partnerSubmitted
        : undefined,
    message: optionalString(raw.message),
  };
}

export function normalizeAiJob(raw: JsonRecord): AiJob {
  return {
    id: String(raw.id ?? raw.jobId ?? ""),
    status: String(raw.status ?? "QUEUED").toUpperCase() as AiJob["status"],
    progress: optionalNumber(raw.progress),
    message: optionalString(raw.message),
    itineraryId: optionalString(raw.itineraryId ?? raw.draftId),
    error: optionalString(raw.error ?? raw.errorMessage),
    provider: optionalString(raw.provider),
    providerConfigured:
      typeof raw.providerConfigured === "boolean"
        ? raw.providerConfigured
        : undefined,
    createdAt: optionalString(raw.createdAt),
    updatedAt: optionalString(raw.updatedAt),
  };
}

function normalizeItinerary(raw: Itinerary): Itinerary {
  const record = raw as Itinerary & JsonRecord;
  return {
    ...raw,
    id: String(record.id),
    status: String(record.status ?? "AI_DRAFT").toUpperCase() as Itinerary["status"],
    days: Array.isArray(record.days) ? record.days : [],
  };
}

function normalizeStatus(value: unknown): ContentStatus | null {
  const normalized = optionalString(value)?.toUpperCase();
  return normalized &&
    ["DRAFT", "NEEDS_REVIEW", "PUBLISHED", "DISABLED"].includes(normalized)
    ? (normalized as ContentStatus)
    : null;
}

function isRecord(value: unknown): value is JsonRecord {
  return Boolean(value) && typeof value === "object" && !Array.isArray(value);
}

function optionalString(value: unknown): string | undefined {
  return value === null || value === undefined || value === ""
    ? undefined
    : String(value);
}

function optionalNumber(value: unknown): number | undefined {
  if (value === null || value === undefined || value === "") return undefined;
  const number = Number(value);
  return Number.isFinite(number) ? number : undefined;
}

function nullableNumber(value: unknown): number | null {
  return optionalNumber(value) ?? null;
}

function stringArray(value: unknown): string[] {
  return Array.isArray(value)
    ? value
        .filter((item): item is string => typeof item === "string")
        .map((item) => item.trim())
        .filter(Boolean)
    : [];
}

function isSafeHttpUrl(value: string) {
  try {
    const url = new URL(value);
    return url.protocol === "http:" || url.protocol === "https:";
  } catch {
    return false;
  }
}
