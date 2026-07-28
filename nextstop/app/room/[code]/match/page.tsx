import MatchView from "@/components/match/MatchView";

export default async function Page({
  params,
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  return <MatchView code={code.toUpperCase()} />;
}
