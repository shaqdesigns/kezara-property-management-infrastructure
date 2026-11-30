# Kezara Platform: Implementation Guide

This guide takes you from the zip file to a running system on your laptop, then to a live deployment. Read section 1 first: it explains what was and was not tested before you received this.

## 0. What you have

```
kezara/
  database/    01_schema.sql, 02_app_login.sql      (run in SSMS)
  backend/     Spring Boot 3 API (Java 17+, Maven)
  frontend/    Node.js 20+ website and staff area (Express + EJS)
  docs/        API.md, this guide
```

How the pieces fit:

```
Visitor's browser --> Node frontend (port 3000) --> Spring Boot API (port 8080) --> SQL Server
Staff browser     --> Node frontend /admin      -->        (JWT)
```

The browser only ever talks to Node. Node holds the shared `PUBLIC_API_KEY` and calls Spring server-to-server, so the key never reaches a browser. Staff sign in through Node, which keeps their token in an httpOnly cookie.

## 1. Honest status of this scaffold

| Part | Status |
|---|---|
| Node frontend | Installed, syntax-checked and smoke-tested here against a stand-in API: all public pages, quote and repair forms, CSRF, honeypot, tracking and every admin page render and work. |
| Spring Boot backend | Written with care and includes an integration test suite (`KezaraApiTest`), but **it could not be compiled or run where it was generated** (no access to Maven Central). Expect to fix a few small compile errors on the first build. |
| SQL scripts | Written for SQL Server but **not executed** against a real server. |
| End to end | Not tested. You will do that in section 4. |

So your first job is `mvn clean verify`. If it reports errors, paste them back and they are usually one-line fixes.

## 2. Install the tools

- JDK 17 or newer (21 is fine) and Maven 3.9+
- Node.js 20 or newer
- SQL Server (Developer or Express edition) with TCP/IP enabled, and SSMS
- Optional: Postman or the Swagger UI the API serves

## 3. Database (SSMS)

1. Connect to your SQL Server instance in SSMS as an administrator.
2. Open `database/01_schema.sql` and execute it. It creates `KezaraDB` and the tables `users`, `leads`, `service_requests`, `status_history`, plus the phase 2 tables `clients` and `properties`.
3. Open `database/02_app_login.sql`, **change the placeholder password**, and execute it. This creates a limited login `kezara_app` (read/write only, no schema changes). The API uses this account, never `sa`.
4. Make sure SQL Server accepts TCP connections on port 1433 (SQL Server Configuration Manager, Protocols, TCP/IP enabled) and that mixed-mode authentication is on, because `kezara_app` is a SQL login.

There is no migration tool yet. When the schema changes, add numbered scripts (`03_...sql`) and keep them in git. Move to Flyway when you have more than one environment.

## 4. Run it locally

### 4.1 Backend

Generate two secrets (PowerShell):

```powershell
-join ((1..64) | ForEach-Object { '{0:x}' -f (Get-Random -Max 16) })
```

Run it twice: one value for `JWT_SECRET`, one for `PUBLIC_API_KEY`. Then set the environment and start:

```powershell
cd backend
$env:DB_PASSWORD   = "the password you set in 02_app_login.sql"
$env:JWT_SECRET    = "<64 hex chars>"
$env:PUBLIC_API_KEY= "<64 hex chars>"
$env:ADMIN_EMAIL   = "you@yourdomain.co.ke"
$env:ADMIN_PASSWORD= "a-long-password-10+chars"

mvn clean verify
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

(bash: use `export NAME=value`.)

- The API refuses to start if `DB_PASSWORD`, `JWT_SECRET` (min 32 chars) or `PUBLIC_API_KEY` is missing. That is deliberate.
- `ADMIN_EMAIL` and `ADMIN_PASSWORD` create the first administrator **only when the users table is empty**. Remove them from the environment afterwards.
- The `dev` profile relaxes TLS to the database for a local server. Never use it in production.
- Swagger UI: http://localhost:8080/swagger-ui.html

Optional environment variables: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_ENCRYPT`, `DB_TRUST_CERT`, `JWT_TTL_MINUTES`, `SWAGGER_ENABLED`, `PORT`, `ADMIN_NAME`.

### 4.2 Frontend

```powershell
cd frontend
copy .env.example .env
# edit .env: set PUBLIC_API_KEY (same value as the backend) and COOKIE_SECRET (32+ chars)
npm install
npm start
```

Open http://localhost:3000. Staff sign in at http://localhost:3000/admin using the admin account from step 4.1. For auto-reload while developing, use `npm run dev` if you have added nodemon, or simply restart.

### 4.3 First end-to-end check

1. Submit the quote form at `/quote`. You should land on a page showing a reference like `QT-2026-K7M2PA`.
2. Submit a repair at `/request`, then use `/track` with the reference and the same phone number.
3. Sign in at `/admin`. The dashboard should count both. Open each item, change its status, assign it, and check the history list.
4. Try an invalid status jump (use the API in Swagger): you should get `409`.
5. As ADMIN, create a STAFF user at `/admin/users`, sign in as them, and confirm the Staff menu is hidden and `POST /api/v1/admin/users` returns 403.

## 5. How the code is organised

Backend, package `com.kezara.platform`:

| Package | Responsibility |
|---|---|
| `web` | Controllers (`PublicController`, `AuthController`, `AdminLeadController`, `AdminRequestController`, `AdminMiscController`) and the global error handler |
| `service` | Business rules: `LeadService`, `ServiceRequestService`, `StatusFlow` (allowed transitions), `ReferenceGenerator`, `HistoryService`, `NotificationService` |
| `security` | `SecurityConfig`, `PublicKeyFilter`, `JwtAuthFilter`, `RateLimitFilter`, `JwtService` |
| `domain`, `repo` | JPA entities and Spring Data repositories |
| `dto` | Request and response records with validation annotations |

Frontend:

| Path | Responsibility |
|---|---|
| `src/server.js` | Express setup, security headers (strict CSP), CSRF, rate limits |
| `src/routes/public.js`, `admin.js` | Page routes |
| `src/api.js` | The only place that calls the Spring API |
| `src/content.js` | Service descriptions and form option lists (edit your copy here) |
| `src/views` | EJS templates |
| `public` | CSS, one small JS file, logo |

## 6. Extending it

**Add a field to the quote form.** Add the column in a new SQL script, the property in `Lead.java`, the field in `LeadCreate` and `LeadView` (`Dtos.java`), map it in `LeadService`, then add the input to `quote.ejs` and the field name to the list in `routes/public.js`.

**Add a status or a transition.** Edit the enum in `Enums.java`, the `CHECK` constraint in SQL, and the table in `StatusFlow.java`. The tests in `KezaraApiTest` show how to assert a transition.

**Notifications (the next thing to build).** `NotificationService` is a seam that currently only logs references. Implement it to send:
- an SMS or WhatsApp confirmation to the visitor (Africa's Talking or a WhatsApp Business provider)
- an email or Slack alert to the team, immediately for `EMERGENCY` requests

Keep the personal data out of logs, as the current implementation does.

**Phase 2: tenants, rent and M-Pesa.** The `clients` and `properties` tables are ready. Add `units`, `leases` and a `rent_ledger` (one row per charge and per payment), then integrate the Safaricom Daraja API (C2B for paybills, STK Push for prompts). Do this only after you hold a property management licence and real clients, and have a lawyer review how you hold client money.

## 7. Security checklist before going live

- [ ] New, long, random `JWT_SECRET`, `PUBLIC_API_KEY`, `COOKIE_SECRET`; stored in your host's secret store, not in git
- [ ] `.env` is in `.gitignore` (it is) and was never committed
- [ ] `ADMIN_EMAIL` / `ADMIN_PASSWORD` removed after the first start; the first admin's password changed
- [ ] `SWAGGER_ENABLED=false`
- [ ] `NODE_ENV=production` (turns on secure cookies and caching) and the site served over HTTPS only
- [ ] `TRUST_PROXY` set correctly for your reverse proxy so rate limits see real visitor IPs
- [ ] API port 8080 not exposed to the internet: only the Node server can reach it
- [ ] SQL Server not exposed to the internet; app uses `kezara_app` with a strong password; `DB_ENCRYPT=true` with a valid certificate
- [ ] Database backups scheduled and a restore actually tested
- [ ] `npm audit` and `mvn dependency-check` (or Dependabot) run regularly
- [ ] Rate limiting moved to Redis if you run more than one API instance

## 8. Deployment outline

A small, sensible first setup on one Windows or Linux VM (or two small Azure/AWS instances):

1. SQL Server (managed, e.g. Azure SQL, is better than self-hosting) with a nightly backup.
2. Build the API: `mvn clean package`, run `java -jar target/*.jar` as a service (systemd or a Windows service wrapper) with the environment variables set.
3. Run the frontend with `npm ci --omit=dev` and `node src/server.js` under a process manager (pm2 or systemd).
4. Put a reverse proxy (nginx, Caddy or IIS ARR) in front of Node, terminate HTTPS there, and set `TRUST_PROXY=1`.
5. Point your domain at it and check `/healthz`.

## 9. Compliance and content (not code, but needed before launch)

- **Data Protection Act, 2019:** register with the Office of the Data Protection Commissioner as a data controller/processor. The forms record consent, and the privacy page at `/privacy` is a **template that your advocate must review**.
- **Registrations:** the footer shows EARB and NCA numbers only if you set `EARB_NO` and `NCA_NO`. Do not advertise property management or building services you are not yet licensed or registered for.
- **Service lists and wording** in `src/content.js` are drafts. Edit them to match what you actually offer.
- **Contact details:** set `CONTACT_PHONE`, `CONTACT_EMAIL`, `CONTACT_ADDRESS` and `WHATSAPP_NUMBER` in `.env`; blank values are hidden.

## 10. Troubleshooting

| Symptom | Likely cause |
|---|---|
| API exits at start with "Could not resolve placeholder" | A required environment variable is missing |
| `Login failed for user 'kezara_app'` | Password mismatch, or the SQL login/mixed mode was not set up (section 3) |
| `The server selected protocol version TLS10...` or certificate errors | Use the `dev` profile locally, or install a proper certificate and keep `DB_ENCRYPT=true` |
| Website shows "something went wrong" on forms | `API_BASE_URL` wrong, API not running, or `PUBLIC_API_KEY` differs between backend and frontend (API returns 401) |
| Forms say "session expired" | Cookies blocked, or `COOKIE_SECRET` changed while the page was open; reload the form |
| Admin sign-in loops back to login | Token cookie not set: in production the site must be on HTTPS (secure cookie) |
| 429 responses | Rate limit hit; wait, or raise limits in `RateLimitFilter` for testing |
