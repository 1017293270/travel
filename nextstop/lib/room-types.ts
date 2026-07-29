import type { VoteState } from "./api-types";

export type RoomStatus =
  | "waiting"
  | "preferences"
  | "ready"
  | "WAITING"
  | "PREFERENCES"
  | "READY"
  | string;

export type PaceValue = "slow" | "balanced" | "full";

export interface RoomMember {
  id: string;
  displayName: string;
  departureCity: string;
  color: string;
  avatarUrl?: string | null;
  avatarVersion?: number | null;
  role: "owner" | "guest" | "OWNER" | "GUEST";
  pace: PaceValue | null;
  interests: string[];
  preferencesCompleted: boolean;
  joinedAt: string;
}

export interface Room {
  code: string;
  name: string;
  startDate: string;
  endDate: string;
  budget: number;
  status: RoomStatus;
  currentMemberId: string | null;
  members: RoomMember[];
  voteState?: VoteState;
  myVotes?: VoteState["votes"];
  voteSubmitted?: boolean;
  partnerVoteSubmitted?: boolean;
  revealed?: boolean;
}

export type RoomResponse = Room;

export const paceOptions: Array<{
  value: PaceValue;
  title: string;
  description: string;
}> = [
  {
    value: "slow",
    title: "慢慢走",
    description: "每天两三个地方，留时间发呆和偶遇。",
  },
  {
    value: "balanced",
    title: "刚刚好",
    description: "重点景点不错过，也不把旅行排成上班。",
  },
  {
    value: "full",
    title: "尽量多看",
    description: "愿意早起和多走路，把时间用得更满。",
  },
];

export const interestOptions = [
  "自然山水",
  "古城老街",
  "地道小吃",
  "博物馆",
  "户外徒步",
  "咖啡书店",
  "海边度假",
  "摄影打卡",
  "夜市烟火",
  "非遗体验",
] as const;
