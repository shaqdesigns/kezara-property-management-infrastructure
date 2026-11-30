# Kezara Property and Infrastructure Group: web platform (MVP)

Public website with a quote request form, a repair request form with tracking, and a staff admin area for working the leads and requests.

- **Backend:** Java Spring Boot 3 REST API (`backend/`)
- **Frontend:** Node.js, Express, EJS (`frontend/`)
- **Database:** Microsoft SQL Server, managed in SSMS (`database/`)
- **Docs:** [`docs/API.md`](docs/API.md) and [`docs/IMPLEMENTATION_GUIDE.md`](docs/IMPLEMENTATION_GUIDE.md)

## Quick start

1. Run `database/01_schema.sql` then `database/02_app_login.sql` in SSMS (change the password in the second one).
2. Backend: set `DB_PASSWORD`, `JWT_SECRET`, `PUBLIC_API_KEY`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, then `cd backend && mvn clean verify && mvn spring-boot:run -Dspring-boot.run.profiles=dev`
3. Frontend: `cd frontend && cp .env.example .env` (fill in the keys), then `npm install && npm start`
4. Open http://localhost:3000 and sign in at http://localhost:3000/admin

Read the implementation guide first: it states exactly what has and has not been tested.
