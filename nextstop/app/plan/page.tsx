import { redirect } from "next/navigation";

export default async function Page({
  searchParams,
}: {
  searchParams: Promise<{ room?: string; city?: string }>;
}) {
  const { room: roomParam, city } = await searchParams;
  const room = roomParam?.trim().toUpperCase();
  if (!room) redirect("/start");
  const query = city ? `?city=${encodeURIComponent(city)}` : "";
  redirect(`/room/${room}/plan${query}`);
}
