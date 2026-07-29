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

For the current IP-only production host, add the production Compose overlay:

```sh
docker compose \
  -f docker-compose.yml \
  -f docker-compose.production.yml \
  up -d --build --wait
```

The overlay keeps the bundled Nginx diagnostic port on
`127.0.0.1:3001`, publishes Caddy only on port 443, forces secure session
cookies, and requests a short-lived public IP certificate from Let's Encrypt.
The HTTP challenge is disabled, so certificate validation and renewal use
TLS-ALPN on TCP 443. Caddy persists its ACME account and certificates in the
`caddy_data` volume and renews the short-lived certificate automatically.
Allow TCP 443 in the cloud firewall; UDP 443 is optional and enables HTTP/3.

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

Each run creates one timestamp-matched backup pair under `deploy/backups`:

- `nextstop-YYYYMMDDTHHMMSSZ.dump`: PostgreSQL custom archive.
- `nextstop-YYYYMMDDTHHMMSSZ-avatars.tar.gz` on Unix, or
  `nextstop-YYYYMMDDTHHMMSSZ-avatars.zip` on Windows: the complete
  `avatar_data` volume.

Avatar archives contain an internal version/timestamp manifest. Restore rejects
missing manifests, empty ad-hoc archives, unsafe paths, and mismatched pairs.

The scripts refuse to overwrite existing paths. After a successful backup, they
prune only matching database and avatar archives older than the configured
retention window. The default is 7 days. Set `BACKUP_RETENTION_DAYS`, or pass
PowerShell `-RetentionDays`, to retain them longer.

To keep database avatar references consistent with the filesystem snapshot, a
backup briefly stops the API writer when it is running, then restarts it in the
cleanup path even if backup creation fails. Run backups during a low-traffic
window; the web and Nginx containers stay up, but API requests can fail during
that short maintenance interval.

Linux/macOS/WSL:

```sh
sh deploy/backup-postgres.sh
```

Windows PowerShell:

```powershell
.\deploy\backup-postgres.ps1
.\deploy\backup-postgres.ps1 -RetentionDays 30
```

On the production host, install the included systemd units after
`/opt/nextstop/current` points to the active release:

```sh
sudo install -m 0644 deploy/systemd/nextstop-backup.service \
  /etc/systemd/system/nextstop-backup.service
sudo install -m 0644 deploy/systemd/nextstop-backup.timer \
  /etc/systemd/system/nextstop-backup.timer
sudo systemctl daemon-reload
sudo systemctl enable --now nextstop-backup.timer
```

The timer runs daily at 03:30 Asia/Shanghai with up to 15 minutes of randomized
delay. Verify it with `systemctl list-timers nextstop-backup.timer` and run an
initial backup with `systemctl start nextstop-backup.service`.

Verify a complete pair without changing persistent data:

```powershell
.\deploy\restore-nextstop.ps1 `
  -DatabaseBackup .\deploy\backups\nextstop-YYYYMMDDTHHMMSSZ.dump `
  -AvatarBackup .\deploy\backups\nextstop-YYYYMMDDTHHMMSSZ-avatars.zip `
  -VerifyOnly
```

```sh
sh deploy/restore-nextstop.sh \
  --database deploy/backups/nextstop-YYYYMMDDTHHMMSSZ.dump \
  --avatars deploy/backups/nextstop-YYYYMMDDTHHMMSSZ-avatars.tar.gz \
  --verify-only
```

The verifier checks the PostgreSQL custom archive, rejects mismatched timestamps
and unsafe avatar archive paths, and does not stop application services.

Copy both verified files to encrypted off-host storage as one unit. The local
pruning policy does not replace off-host retention or scheduled restore drills.
Keep the original filenames: restore refuses renamed or timestamp-mismatched
pairs to reduce the chance of combining unrelated database and avatar states.

## Disaster restore

The restore scripts are deliberately destructive and only target the live
`POSTGRES_DB` plus its paired `avatar_data` volume. Before running one:

1. Keep an additional copy of the current backup pair off the host.
2. Run the matching `--verify-only` / `-VerifyOnly` command.
3. Confirm the selected database and avatar filenames have the same timestamp.
4. Schedule downtime. The script stops only `api`, `web`, and `nginx` services
   that were running; PostgreSQL stays available for the restore.

Windows PowerShell:

```powershell
.\deploy\restore-nextstop.ps1 `
  -DatabaseBackup .\deploy\backups\nextstop-YYYYMMDDTHHMMSSZ.dump `
  -AvatarBackup .\deploy\backups\nextstop-YYYYMMDDTHHMMSSZ-avatars.zip `
  -ConfirmRestore RESTORE_LIVE
```

Linux/macOS/WSL:

```sh
sh deploy/restore-nextstop.sh \
  --database deploy/backups/nextstop-YYYYMMDDTHHMMSSZ.dump \
  --avatars deploy/backups/nextstop-YYYYMMDDTHHMMSSZ-avatars.tar.gz \
  --confirm RESTORE_LIVE
```

The scripts copy both archives into private temporary paths, fully restore the
dump into a staging database before downtime, stage avatar files, stop
application writers, atomically rename the databases, replace the avatar volume,
and restart only the services that were previously running. Restarts use
`--no-deps --wait`, so success means those services passed health checks.

The former live database is retained as `nextstop_before_<restore-id>` and its
name is printed on success. Keep it until the smoke test passes, then remove it
explicitly with `dropdb`. If a destructive phase fails, writers intentionally
remain stopped and the script prints the rollback database name when a switch
already occurred; repair or roll back before starting `api`, `web`, or `nginx`.

After a successful restore:

```sh
docker compose ps
docker compose logs --tail=200 api
curl -fsS http://127.0.0.1:3001/healthz
```

Then run `deploy/smoke-test.ps1` against the restored stack. The first API start
also lets Flyway apply migrations newer than the restored archive.

## Updates and shutdown

Build application updates before replacing containers:

```sh
docker compose build
docker compose up -d
```

`docker compose down` stops containers but keeps named volumes. Do not add
`--volumes` unless permanent database and Redis deletion is explicitly intended
and a verified backup exists.
