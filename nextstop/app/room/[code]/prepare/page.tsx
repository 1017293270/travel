import PrepareView from "@/components/prepare/PrepareView";

export default async function Page({
  params,
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  return <PrepareView code={code.toUpperCase()} />;
}
