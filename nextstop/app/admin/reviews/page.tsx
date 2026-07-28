import AdminResourcePage from "@/components/admin/AdminResourcePage";

export default function Page() {
  return (
    <AdminResourcePage
      resource="reviews"
      queryResource="places"
      queryParams={{ status: "NEEDS_REVIEW" }}
      title="内容审核"
      description="核对 AI 整理内容与外部事实差异；发布、停用与人工修订都会写入审计日志。"
      reviewable
      columns={[
        { key: "name", label: "内容", width: "25%" },
        { key: "category", label: "对象类型", width: "14%" },
        { key: "source", label: "证据来源", width: "18%" },
        { key: "status", label: "状态", width: "15%" },
        { key: "fetchedAt", label: "更新时间", width: "20%" },
      ]}
    />
  );
}
