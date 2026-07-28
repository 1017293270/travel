import AdminResourcePage from "@/components/admin/AdminResourcePage";

export default function Page() {
  return (
    <AdminResourcePage
      resource="cities"
      title="城市目录"
      description="查看全国城市档案、更新时间与同步状态，并按城市触发增量刷新。"
      refreshable
      columns={[
        { key: "name", label: "城市", width: "18%" },
        { key: "provinceName", label: "省份", width: "16%" },
        { key: "adcode", label: "行政编码", width: "14%" },
        { key: "updatedAt", label: "最近更新", width: "26%" },
      ]}
    />
  );
}
