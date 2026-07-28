import { redirect } from "next/navigation";

export default async function Page({
  searchParams,
}: {
  searchParams: Promise<{ room?: string }>;
}) {
  const { room: roomParam } = await searchParams;
  const room = roomParam?.trim().toUpperCase();
  redirect(room ? `/room/${room}/explore` : "/start");
}
