# NextStop self-hosted operations

## First start

1. Copy `.env.example` to `.env`.
2. Replace every `replace-with-...` value with a unique random secret. Keep
   `.env` outside version control and restrict it to the deployment operator.
3. Add provider keys only on the server. Empty provider keys are supported and
   the application should report that the corresponding source is not
   configured.
4. Validate and start:

   ```sh
   docker compose config --quiet
   docker compose up -d --build
   docker compose ps
   ```

Only Nginx publishes a host port. PostgreSQL, Redis, the Java API, and Next.js
remain reachable solely on the Compose network.

Keep `NEXT_PUBLIC_API_BASE_URL=/api/v1`. Browser requests must remain same-origin;
Nginx owns the API split, so production does not require a browser CORS
allowlist. The Web container's private proxy target is fixed to
`http://api:8080` by Compose.

`MINIMAX_BASE_URL` must point to the complete Responses endpoint
(`/v1/responses`), while `MINIMAX_ANTHROPIC_BASE_URL` is the base used by the
optional server-side web-search adapter. The included defaults already match
the Java configuration.

## HTTPS

The bundled Nginx listens on unprivileged port 8080 inside the container and
preserves an incoming `X-Forwarded-Proto` header. The published port binds to
`APP_BIND_ADDRESS=127.0.0.1` by default. In production, terminate TLS at a host
reverse proxy and forward to that loopback port; the proxy must overwrite or
append a valid `X-Forwarded-For` value. Nginx trusts only loopback and RFC 1918
proxy addresses, restores the last non-trusted client address, and applies API
limits per client. If the reverse proxy runs on another network, add only that
proxy's exact CIDR to `set_real_ip_from`; do not expose the port publicly while
trusting arbitrary forwarded headers.

Keep `SESSION_COOKIE_SECURE=true`. For an explicit local HTTP-only test, set it
to `false`; never use that setting for an Internet-facing deployment.

## Full-stack smoke test

The PowerShell smoke test creates a real temporary room and uses two independent
cookie jars. It verifies Nginx health, CSRF/session persistence, room creation,
second-member join, the national directory, and that the second member cannot
read the first member's candidate cities before submitting.

For the default local HTTP URL, first set this in `.env`:

```text
SESSION_COOKIE_SECURE=false
```

Then run:

```powershell
.\deploy\smoke-test.ps1
```

For an HTTPS deployment or non-default port:

```powershell
.\deploy\smoke-test.ps1 -BaseUrl "https://travel.example.com"
```

The script fails early with a targeted message when Secure cookies are used
over plain HTTP. It leaves the timestamped smoke room in PostgreSQL because the
public API intentionally has no destructive room-delete operation.

## Health and logs

```sh
docker compose ps
docker compose logs --tail=200 api
docker compose logs --tail=200 nginx
curl -fsS http://127.0.0.1:3001/healthz
```

The API health check prefers Spring Boot readiness and falls back to the
aggregate Actuator health endpoint. Nginx will not start until both API and web
are healthy.

## Backups

The scripts create a timestamped PostgreSQL custom archive under
`deploy/backups` and refuse to overwrite an existing path. After a successful
backup, they prune only matching `nextstop-*.dump` files older than the
configured retention window. The default is 7 days; set `BACKUP_RETENTION_DAYS`
or the PowerShell `-RetentionDays` argument to retain them longer.

Linux/macOS/WSL:

```sh
sh deploy/backup-postgres.sh
```

Windows PowerShell:

```powershell
.\deploy\backup-postgres.ps1
```

Verify an archive without restoring it:

```sh
docker compose exec -T postgres pg_restore --list \
  < deploy/backups/nextstop-YYYYMMDDTHHMMSSZ.dump
```

Copy verified archives to encrypted off-host storage. The local pruning policy
does not replace off-host retention or restore testing.

Before any restore, create a separate empty database and restore into that
database first. Do not restore over the live `POSTGRES_DB`.

## Updates and shutdown

Build application updates before replacing containers:

```sh
docker compose build
docker compose up -d
```

`docker compose down` stops containers but keeps named volumes. Do not add
`--volumes` unless permanent database and Redis deletion is explicitly intended
and a verified backup exists.
