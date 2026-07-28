import AdminResourcePage from "@/components/admin/AdminResourcePage";

export default function Page() {
  return (
    <AdminResourcePage
      resource="ai-runs"
      title="AI 运行记录"
      description="查看 MiniMax 模型、耗时、Token 用量、引用数量和服务端校验结果，不展示完整偏好提示词。"
      columns={[
        { key: "model", label: "模型", width: "18%" },
        { key: "type", label: "用途", width: "16%" },
        { key: "status", label: "状态", width: "14%" },
        { key: "inputTokens", label: "输入 Token", width: "12%" },
        { key: "outputTokens", label: "输出 Token", width: "12%" },
        { key: "createdAt", label: "发起时间", width: "20%" },
      ]}
    />
  );
}
