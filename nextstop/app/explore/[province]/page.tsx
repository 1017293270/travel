import { redirect } from "next/navigation";

export default async function Page({
  searchParams,
}: {
  searchParams: Promise<{ room?: string; city?: string }>;
}) {
  const { room: roomParam, city } = await searchParams;
  const room = roomParam?.trim().toUpperCase();
  if (!room) redirect("/start");
  redirect(
    city
      ? `/room/${room}/city/${city}`
      : `/room/${room}/explore`,
  );
}
