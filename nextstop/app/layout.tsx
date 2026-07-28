import type { Metadata } from "next";
import { Noto_Serif_SC } from "next/font/google";
import "misans/lib/Normal/MiSans-Regular.min.css";
import "misans/lib/Normal/MiSans-Semibold.min.css";
import "misans/lib/Normal/MiSans-Bold.min.css";
import TopNav from "@/components/TopNav";
import QueryProvider from "@/components/providers/QueryProvider";
import "./globals.css";

const serifSC = Noto_Serif_SC({
  subsets: ["latin"],
  weight: ["600"],
  variable: "--font-serif-sc",
  display: "swap",
});

export const metadata: Metadata = {
  title: "下一站 - 两个人共同决定的旅行",
  description: "发现目的地、表达偏好、找到共同选择、共同制定行程。",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="zh-CN" className={serifSC.variable}>
      <body>
        <QueryProvider>
          <TopNav />
          {children}
        </QueryProvider>
      </body>
    </html>
  );
}
