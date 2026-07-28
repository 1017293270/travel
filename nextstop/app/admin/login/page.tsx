import type { Metadata } from "next";
import AdminLoginView from "@/components/admin/AdminLoginView";

export const metadata: Metadata = {
  title: "管理台登录 · 下一站",
};

export default function Page() {
  return <AdminLoginView />;
}
