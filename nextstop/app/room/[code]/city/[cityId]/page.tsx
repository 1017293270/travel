import CityDetailView from "@/components/city/CityDetailView";

export default async function Page({
  params,
}: {
  params: Promise<{ code: string; cityId: string }>;
}) {
  const { code, cityId } = await params;
  return (
    <CityDetailView
      code={code.toUpperCase()}
      cityId={cityId}
    />
  );
}
