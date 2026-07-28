import AdminResourcePage from "@/components/admin/AdminResourcePage";

export default function Page() {
  return (
    <AdminResourcePage
      resource="jobs"
      title="同步任务"
      description="检查城市增量同步、重试次数和失败原因；超过自动重试上限后可人工重新入队。"
      retryable
      columns={[
        { key: "type", label: "任务类型", width: "18%" },
        { key: "status", label: "状态", width: "14%" },
        { key: "attempts", label: "已尝试", width: "10%" },
        { key: "maxAttempts", label: "上限", width: "10%" },
        { key: "lastError", label: "最近错误", width: "25%" },
        { key: "updatedAt", label: "更新时间", width: "20%" },
      ]}
    />
  );
}
