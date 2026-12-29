# Production deployment

| Piece | Where |
| --- | --- |
| API | VPS `/srv/apps/mitienda` (Docker Compose), published on `127.0.0.1:8082`, reverse proxied by host nginx at `https://api.mitienda.camidar.com` |
| Database | `postgres:16-alpine` container `mitienda-db` (no host port), volume `mitienda_pgdata` |
| Frontend | Cloudflare Pages, `https://mitienda.camidar.com` |

## 1. Backend on the VPS

Build the jar locally:

```bash
(cd backend && ./mvnw -q -DskipTests package)
```

Create `/srv/apps/mitienda` and upload the jar and compose file:

```bash
ssh root@<vps> 'mkdir -p /srv/apps/mitienda'
scp backend/target/mitienda-backend-0.0.1-SNAPSHOT.jar root@<vps>:/srv/apps/mitienda/app.jar
scp deploy/docker-compose.prod.yml root@<vps>:/srv/apps/mitienda/docker-compose.yml
```

On the VPS create `/srv/apps/mitienda/.env` (mode 600):

```dotenv
DB_NAME=mitienda
DB_USER=mitienda
DB_PASSWORD=<openssl rand -base64 24>
JWT_SECRET=<openssl rand -base64 32>
JWT_ISSUER=mitienda
JWT_ACCESS_TOKEN_TTL=PT1H
CORS_ALLOWED_ORIGINS=https://mitienda.camidar.com
```

`JWT_SECRET` must decode from Base64 to at least 32 bytes. Start the stack:

```bash
cd /srv/apps/mitienda
docker compose up -d
docker compose logs -f api   # wait for "Started MitiendaBackendApplication"
ss -tlnp | grep 8082         # must listen on 127.0.0.1:8082 only
```

Flyway runs the migrations on startup.

## 2. nginx + TLS

Prerequisite: DNS record `api.mitienda.camidar.com` → VPS IP, DNS only (grey cloud).

```bash
cp deploy/nginx-api.conf /etc/nginx/sites-available/mitienda-api
ln -s ../sites-available/mitienda-api /etc/nginx/sites-enabled/mitienda-api
nginx -t && systemctl reload nginx
certbot --nginx -d api.mitienda.camidar.com
```

## 3. Cloudflare Pages (frontend)

Connect the GitHub repository `CARLOSARQU/mitienda` in Cloudflare Pages:

- Root directory: `frontend`
- Build command: `npm run build`
- Build output directory: `dist/frontend/browser`
- Environment variable: `NODE_VERSION=22`
- Custom domain: `mitienda.camidar.com`

The production build already points to `https://api.mitienda.camidar.com`
(`frontend/src/environments/environment.production.ts`), and
`frontend/public/_redirects` provides the SPA fallback.

## 4. Superadmin

The superadmin is a global account (`app_user.is_superadmin = true`, no
`shop_membership`). Phone is stored in E.164 format (`+51987654321`). Insert it
with a BCrypt hash (generated separately):

```bash
docker exec -i mitienda-db psql -U mitienda -d mitienda <<'SQL'
INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active)
VALUES ('+51987654321', 'Superadmin', '<bcrypt-hash>', true, true)
ON CONFLICT (phone) DO UPDATE
SET full_name = EXCLUDED.full_name,
    password_hash = EXCLUDED.password_hash,
    is_superadmin = true,
    active = true,
    updated_at = now();
SQL
```

## 5. Backups

```bash
install -m 755 deploy/backup-mitienda.sh /usr/local/bin/backup-mitienda.sh
echo '0 3 * * * root /usr/local/bin/backup-mitienda.sh' > /etc/cron.d/mitienda-backup
```

Dumps are written to `/srv/backups/mitienda/` and kept for 14 days.

## Redeploying the API

```bash
(cd backend && ./mvnw -q -DskipTests package)
scp backend/target/mitienda-backend-0.0.1-SNAPSHOT.jar root@<vps>:/srv/apps/mitienda/app.jar
ssh root@<vps> 'cd /srv/apps/mitienda && docker compose up -d --force-recreate api'
```
