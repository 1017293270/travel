import PlanView from "@/components/plan/PlanView";

export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ code: string }>;
  searchParams: Promise<{ city?: string }>;
}) {
  const [{ code }, { city }] = await Promise.all([params, searchParams]);
  return (
    <PlanView
      code={code.toUpperCase()}
      initialCityId={city}
    />
  );
}
