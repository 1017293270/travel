import Avatar from "@/components/Avatar";
import type { RoomMember } from "@/lib/room-types";

export default function RoomAvatar({
  member,
  size = "md",
  ring = false,
}: {
  member: Pick<RoomMember, "displayName" | "color">;
  size?: "xs" | "sm" | "md" | "lg";
  ring?: boolean;
}) {
  return (
    <Avatar
      traveler={{ name: member.displayName, color: member.color }}
      size={size}
      ring={ring}
    />
  );
}
