# 下一站 Web

“下一站”的 Next.js 用户端与管理端。房间、目录、投票、匹配、行程和 AI
任务均由根目录 `backend/` 中的 Java API 提供；前端不再包含数据库或 Route
Handlers。

## 页面

- `/start`：创建或加入双人旅行房间
- `/room/[code]`：房间与偏好进度
- `/room/[code]/explore`：全国目录、城市盲选
- `/room/[code]/city/[cityId]`：城市、景点、美食与来源状态
- `/room/[code]/match`：封存等待与匹配揭晓
- `/room/[code]/plan`：MiniMax 行程任务、SSE 进度、草稿差异与采用
- `/admin/*`：目录、审核、任务、AI 运行和供应商状态

旧的 `/explore`、`/match`、`/plan` 会读取 `room` 查询参数并转入房间路由；
没有房间上下文时返回 `/start`。

## 本地运行

先启动 Java API（默认 `http://localhost:8080`），然后：

```bash
npm install
npm run dev
```

Next.js 会将同域 `/api/v1/*` 请求代理到 `API_INTERNAL_BASE_URL`。该值会在
`next build` 时写入路由配置；本地生产构建或容器构建需在构建前设置。开发模式
可直接覆盖：

```text
API_INTERNAL_BASE_URL=http://localhost:8080
NEXT_PUBLIC_API_BASE_URL=/api/v1
```

## 验证

```bash
npm run typecheck
npm run build
```

生产环境由根目录 Nginx 直接将 `/api/v1/*` 转发至 Java API。浏览器只使用同域
地址，以便匿名会话、管理员会话与 CSRF Cookie 正常工作。
