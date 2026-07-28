import PreferencesView from "@/components/room/PreferencesView";

export default async function Page({
  params,
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  return <PreferencesView code={code.toUpperCase()} />;
}
