import AdminResourcePage from "@/components/admin/AdminResourcePage";

export default function Page() {
  return (
    <AdminResourcePage
      resource="places"
      title="景点、食物与体验"
      description="聚合外部事实字段和人工修订，保留每条内容的来源、新鲜度与发布状态。"
      refreshable
      verifiable
      columns={[
        { key: "name", label: "地点", width: "20%" },
        { key: "cityName", label: "城市", width: "14%" },
        { key: "category", label: "类型", width: "12%" },
        { key: "source", label: "来源", width: "14%" },
        { key: "status", label: "状态", width: "15%" },
        { key: "fetchedAt", label: "抓取时间", width: "20%" },
      ]}
    />
  );
}
