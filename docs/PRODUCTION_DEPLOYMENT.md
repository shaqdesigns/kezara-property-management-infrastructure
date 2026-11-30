# Kezara Platform — Production Deployment Guide

## 1. Database Setup (SQL Server + Flyway)
1. Provision SQL Server (Azure SQL or managed MSSQL) and create an empty `KezaraDB`.
2. Run `database/02_app_login.sql` once as `sa`/admin to create the least-privilege `kezara_app` login.
3. On first boot, **Flyway** automatically runs `V1__schema.sql` through `V6__phase5_construction.sql` from `backend/src/main/resources/db/migration/`.
   * If migrating an existing `KezaraDB` that already ran `01_schema.sql`, `spring.flyway.baseline-on-migrate=true` is enabled in `application.properties`.

## 2. Environment & Security
1. Copy `.env.prod.example` to `.env` on the host and generate strong 64-char secrets for `JWT_SECRET`, `PUBLIC_API_KEY`, and `COOKIE_SECRET`.
2. Verify `SWAGGER_ENABLED=false` (set in `docker-compose.prod.yml`) and `kezara.dev.return-invite-token=false` (default in `application.properties`).
3. Leave `EARB_NO` and `NCA_NO` blank until your registration certificates are issued.
4. After the first admin account is created on boot, remove `ADMIN_PASSWORD` from `.env`.

## 3. Email (SPF / DKIM) & WhatsApp
1. Create a Brevo (or SendGrid/SES) account, verify `kezara.co.ke`, and add the **SPF** and **DKIM** TXT records in your DNS so set-password emails do not land in spam.
2. Set `EMAIL_API_KEY`, `EMAIL_FROM`, `STAFF_ALERT_EMAIL`, and `PORTAL_BASE_URL=https://your-domain`.
3. Optionally set `WHATSAPP_API_URL`, `WHATSAPP_TOKEN`, and `STAFF_ALERT_WHATSAPP` for Meta WhatsApp Cloud API alerts.

## 4. Reverse Proxy & Launch
1. Run `docker compose -f docker-compose.prod.yml up -d --build`.
2. Put **nginx** or **Caddy** in front of `127.0.0.1:3000` with TLS/HTTPS (`certbot` or automatic HTTPS) and `X-Forwarded-For` enabled (`TRUST_PROXY=1`).
3. Do **not** expose port `8080` publicly—only `frontend` (`3000`) talks to `backend` (`8080`).
4. Verify `GET /healthz` returns `ok` and schedule daily automated SQL Server + `/app/uploads` backups.
