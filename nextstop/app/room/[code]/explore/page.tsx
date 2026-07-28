import ExploreView from "@/components/explore/ExploreView";

export default async function Page({
  params,
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  return <ExploreView code={code.toUpperCase()} />;
}
