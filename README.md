# 下一站

一个为两位朋友共同制定国内旅行计划的 Web 应用。它保留双人盲选的惊喜感，
同时把城市目录、景点、美食、天气、路线证据和 AI 行程都放进可追溯的数据链路。

## 架构

- `nextstop/`：Next.js 16 App Router、React 18、TypeScript、Tailwind、TanStack Query、
  Axios、Framer Motion
- `backend/`：Java 17、Spring Boot 4.1、Spring Security、JPA、Flyway、
  Redis、Resilience4j、Actuator
- PostgreSQL 17：房间、目录、投票、匹配、行程版本、同步任务与审计
- Redis 7.4：天气/路线缓存、刷新锁
- Nginx：同域入口，`/api/*` 转发到 Java，SSE 禁用代理缓冲

浏览器不会直接接触高德、和风天气或 MiniMax 密钥。没有凭据时，页面会明确显示
“数据源未配置”，不会用演示数据冒充实时结果。

## 启动完整环境

1. 将 `.env.example` 复制为 `.env`，至少替换 PostgreSQL、Redis 和管理员密码。
2. 按需填写 `AMAP_API_KEY`、`QWEATHER_API_KEY`、`QWEATHER_API_HOST`、
   `MINIMAX_API_KEY`。
3. 启动：

```powershell
docker compose up --build -d
```

默认入口是 `http://localhost:3001/start`，管理台是
`http://localhost:3001/admin/login`。入口默认只绑定 `127.0.0.1`；生产环境请
让外层 TLS 代理转发到该端口并正确设置 `X-Forwarded-For`。

供应商镜像拉取受网络影响时，可分别本地运行 PostgreSQL/Redis、Java API 和
Next.js；前端的详细命令见 `nextstop/README.md`。

## 本地验证

```powershell
cd backend
.\mvnw.cmd test

cd ..\nextstop
npm run typecheck
npm run build

cd ..
.\deploy\smoke-test.ps1
```

Smoke 测试会创建两个独立匿名会话，验证创建/加入房间、CSRF、盲选隐私、双方
提交和确定性揭晓。

## 数据更新原则

- 省市目录有离线基线，并可由高德行政区接口按月扩展。
- 景点、美食和体验按首次访问城市时加载；过期缓存继续展示并后台刷新。
- 实时天气缓存 15 分钟，七日预报缓存 6 小时，页面显示观测时间。
- 行程路线只能采用高德返回的矩阵时长；路线失败时不填写猜测值。
- MiniMax 只生成解释和 `AI_DRAFT`，不能直接覆盖正式行程。
- AI 网页核验仅保存摘要与引用，不保存网页正文，也不覆盖高德或人工事实。

## 备份

数据库备份脚本输出 PostgreSQL custom dump 到 `deploy/backups/`，成功后只清理
该目录中超过 7 天的 `nextstop-*.dump`：

```powershell
.\deploy\backup-postgres.ps1
```

Linux/macOS 使用 `deploy/backup-postgres.sh`。生产环境应通过 Windows 任务计划
程序或 cron 每日执行；可用 `BACKUP_RETENTION_DAYS` 调整保留天数。

## 安全说明

- 普通用户使用 256 位匿名令牌，数据库只保存哈希。
- Cookie 为 HttpOnly、SameSite=Lax；生产环境开启 Secure。
- 写请求使用 CSRF，管理员密码使用 Argon2。
- 外部供应商调用有超时、熔断、速率限制和并发隔离。
- 应用日志中的房间上下文只记录哈希；Nginx 访问日志不记录 URL，因此不会落盘房间码。
- 日志不记录完整偏好、供应商密钥或网页正文。
