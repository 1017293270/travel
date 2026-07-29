export type VoteValue = "WANT" | "MAYBE" | "NO";
export type ContentStatus =
  | "DRAFT"
  | "NEEDS_REVIEW"
  | "PUBLISHED"
  | "DISABLED";

export interface SourceMeta {
  source?: string | null;
  sourceUrl?: string | null;
  fetchedAt?: string | null;
  expiresAt?: string | null;
  confidence?: number | null;
  stale?: boolean;
  contentStatus?: ContentStatus | null;
}

export interface Province extends SourceMeta {
  id: string;
  adcode?: string;
  mapName?: string;
  name: string;
  shortName?: string;
  intro?: string;
  theme?: string;
  cityCount?: number;
}

export interface City extends SourceMeta {
  id: string;
  provinceId?: string;
  provinceName?: string;
  adcode?: string;
  name: string;
  pinyin?: string;
  tagline?: string;
  summary?: string;
  bestSeason?: string;
  recommendedDays?: string;
  budgetText?: string;
  imageUrl?: string | null;
  longitude?: number;
  latitude?: number;
  tags?: string[];
  placeCount?: number;
  myVote?: VoteValue | null;
}

export type PlaceCategory =
  | "ATTRACTION"
  | "FOOD"
  | "EXPERIENCE"
  | "HOTEL"
  | string;

export interface PlacePhoto {
  id?: string;
  url: string;
  source?: string;
}

export interface VerificationCitation {
  title: string;
  url: string;
  observedAt?: string | null;
}

export interface LatestVerification {
  summary?: string | null;
  status: ContentStatus;
  citations: VerificationCitation[];
  verifiedAt: string;
  requestId?: string | null;
}

export interface Place extends SourceMeta {
  id: string;
  cityId?: string;
  provider?: string;
  providerPlaceId?: string;
  name: string;
  category: PlaceCategory;
  address?: string;
  longitude?: number;
  latitude?: number;
  rating?: number | null;
  openingHours?: string | null;
  ticketPrice?: number | null;
  priceText?: string | null;
  suggestedDurationMinutes?: number | null;
  description?: string | null;
  officialUrl?: string | null;
  reservationNotice?: string | null;
  photos?: PlacePhoto[];
  latestVerification?: LatestVerification | null;
}

export interface RoomVote {
  cityId: string;
  value: VoteValue;
}

export interface VoteState {
  round?: number;
  submitted?: boolean;
  revealed?: boolean;
  positiveCount?: number;
  submittedMemberCount?: number;
  partnerSubmitted?: boolean;
  votes?: RoomVote[];
}

export interface MatchFit {
  pace?: string;
  budget?: string;
  season?: string;
}

export interface MatchItem {
  cityId: string;
  city?: City;
  score?: number;
  reasons?: string[];
  explanation?: string;
  fit?: MatchFit;
  rank?: number;
}

export interface MatchResponse {
  revealed: boolean;
  submittedByMe?: boolean;
  partnerSubmitted?: boolean;
  results: MatchItem[];
  round?: number;
  /** Stable server-issued identity for the revealed result set. */
  matchFingerprint?: string;
  /** Backward-compatible alias used by older API revisions. */
  fingerprint?: string;
  message?: string;
}

export type ItineraryStatus = "AI_DRAFT" | "ACTIVE" | "ARCHIVED";
export type AiJobStatus =
  | "QUEUED"
  | "RUNNING"
  | "SUCCEEDED"
  | "FAILED"
  | "CANCELLED";

export interface ItineraryItem {
  id: string;
  placeId: string;
  place?: Place;
  startTime?: string;
  endTime?: string;
  transportMode?: string;
  travelMinutes?: number | null;
  estimatedCost?: number | null;
  reason?: string;
  citations?: Array<{ title?: string; url: string }>;
  risks?: string[];
}

export interface ItineraryDay {
  id?: string;
  dayNumber: number;
  date?: string;
  theme?: string;
  items: ItineraryItem[];
  estimatedCost?: number | null;
  rainyDayAlternative?: string | null;
}

export interface Itinerary {
  id: string;
  roomCode?: string;
  cityId?: string;
  city?: City;
  status: ItineraryStatus;
  summary?: string;
  assumptions?: string[];
  risks?: string[];
  days: ItineraryDay[];
  version?: number;
  planningInputVersion?: number;
  planningFactsHash?: string | null;
  stale?: boolean;
  planningConditionsChanged?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface AiJob {
  id: string;
  status: AiJobStatus;
  progress?: number;
  message?: string;
  itineraryId?: string;
  error?: string;
  provider?: string;
  providerConfigured?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface ProviderStatus {
  id?: string;
  provider: string;
  displayName?: string;
  configured: boolean;
  healthy?: boolean;
  lastSuccessAt?: string | null;
  lastFailureAt?: string | null;
  lastError?: string | null;
  successRate?: number | null;
  cacheHitRate?: number | null;
}

export interface AdminPageData<T = Record<string, unknown>> {
  items: T[];
  total?: number;
}
