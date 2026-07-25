# Lead Platform

A lead management app for a small sales team: a public capture form, an authenticated
dashboard with **admin** and **member** roles, a full lead lifecycle (status, assignment,
notes, activity trail), and a documented JSON API.

**Stack:** Spring Boot 3 (Java 17) + Spring Security (JWT) + JPA/H2 · React (Vite) · JUnit 5/MockMvc

---

## 1. Run it in IntelliJ (fastest path)

1. **File → Open** → select the project root (the folder with `pom.xml`). IntelliJ detects
   it as a Maven project and downloads dependencies automatically (needs internet access).
2. Open `src/main/java/com/leadplatform/LeadPlatformApplication.java` and click the green
   ▶ run icon. The API starts on `http://localhost:8080`. An H2 database file is created at
   `./data/leaddb` and seeded with two demo accounts (see below).
3. In a terminal, start the frontend separately for hot-reload development:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open `http://localhost:5173` — Vite proxies `/api` calls to the backend on port 8080.

**Demo credentials** (auto-seeded on first boot):

| Role   | Email                     | Password    |
|--------|---------------------------|-------------|
| Admin  | admin@leadplatform.dev    | Admin123!   |
| Member | member@leadplatform.dev   | Member123!  |

To reset the seed data, stop the app, delete the `data/` folder, and restart.

## 2. Run the tests

```bash
mvn test
```

Runs against an in-memory H2 database (`application-test.yml`), so it never touches your
local `data/` folder. Covers:
- **Auth rules**: login success/failure, missing-field validation, requests without a
  token get `401`, a member hitting an admin-only endpoint gets `403`.
- **Core flow 1**: public capture → admin assigns to a member → member updates status →
  member adds a note → activity trail contains all four events in order.
- **Core flow 2 / permissions**: a member cannot update a lead assigned to someone else,
  cannot reassign a lead to a third party, cannot delete a lead; an admin can.
- **API design**: pagination and status filtering on `GET /api/leads`.

## 3. Build a single deployable jar

The frontend builds directly into Spring's static resources folder, so the whole app ships
as one jar:

```bash
cd frontend && npm install && npm run build && cd ..
mvn -DskipTests package
java -jar target/lead-platform.jar
```

Open `http://localhost:8080` — frontend and API are served from the same origin.

## 4. Deploy (Render.com free tier)

This repo includes a `Dockerfile` and `render.yaml` blueprint.

1. Push this repo to your own GitHub account.
2. Go to [render.com](https://render.com) → **New → Blueprint** → connect the repo. Render
   reads `render.yaml` and provisions a free Docker web service automatically (it also
   generates a random `JWT_SECRET` for you).
3. Wait for the build to finish, then open the URL Render gives you.

**Free-tier disk note:** Render's free web services don't include a persistent disk, so the
H2 database file resets on every redeploy/restart. That's fine for a demo/grading deployment;
for a real production deployment, either add a paid persistent disk or swap the datasource in
`application.yml` to a free Postgres instance (Render, Supabase, Neon all offer one) — the
JPA/Hibernate code doesn't need to change, only the `spring.datasource.*` properties and the
`postgresql` driver dependency.

Any other Docker-friendly free tier (Fly.io, Railway) works the same way with this Dockerfile.

---

## Architecture & data model

```
User (id, name, email, passwordHash, role[ADMIN|MEMBER], createdAt)
Lead (id, name, email, phone, company, source, status, assignedTo -> User, createdAt, updatedAt)
Note (id, lead -> Lead, author -> User, body, createdAt)
ActivityLog (id, lead -> Lead, actor -> User?, type, description, createdAt)
```

- `ActivityLog.actor` is nullable because entries created by the public capture form have no
  authenticated user.
- Every lead mutation (create, status change, assignment, note) writes an `ActivityLog` row
  inside the same transaction, so the trail can never drift from the actual lead state.
- Filtering/sorting on `GET /api/leads` uses a JPA `Specification` so filters compose freely
  (status + assignee + search can all be applied together) without hand-written query strings.

## Roles & permission rules (enforced on both client and server)

The React app hides controls the user can't use (e.g. no delete button for members), but
**the server is the actual authority** — every rule below is enforced in `SecurityConfig`
(`@PreAuthorize`) and `LeadService`/`UserController`, independent of what the UI sends.

| Action                                   | Public | Member                          | Admin |
|-------------------------------------------|:------:|:--------------------------------:|:-----:|
| Submit a lead via the public form          | ✅     | ✅                                | ✅    |
| Log in / view own profile                  | —      | ✅                                | ✅    |
| View all leads, notes, activity            | —      | ✅                                | ✅    |
| Create a lead                              | —      | ✅ (auto-assigned to self)        | ✅    |
| Edit fields / change status on a lead      | —      | only if assigned to them         | ✅    |
| Claim an unassigned lead                   | —      | ✅                                | ✅    |
| Assign/reassign a lead to **another** user | —      | ❌ (403)                          | ✅    |
| Unassign a lead                            | —      | ❌ (403)                          | ✅    |
| Add a note to a lead                       | —      | ✅ (any visible lead)             | ✅    |
| Delete a lead                              | —      | ❌ (403)                          | ✅    |
| Manage users (list/create)                 | —      | ❌ (403)                          | ✅    |

Authentication itself: a request to any `/api/**` route (other than `/api/auth/**`,
`/api/public/**`, `/api/health`) without a valid JWT gets **401**. A valid JWT that lacks
the required role gets **403**.

---

## API documentation

Base URL: `/api`. All authenticated routes expect `Authorization: Bearer <token>`.
All bodies/responses are JSON.

### Auth

**`POST /api/auth/login`** — no auth required
```json
// Request
{ "email": "admin@leadplatform.dev", "password": "Admin123!" }
// 200 OK
{ "token": "<jwt>", "user": { "id": 1, "name": "Alice Admin", "email": "...", "role": "ADMIN", "createdAt": "..." } }
```
`401` on bad credentials, `400` on missing/invalid fields.

**`GET /api/auth/me`** — auth required → `200` current user, `401` if no/invalid token.

### Public lead capture

**`POST /api/public/leads`** — no auth required
```json
// Request
{ "name": "Jane Prospect", "email": "jane@example.com", "phone": "555-0100", "company": "Acme", "message": "Interested in the pro plan" }
// 201 Created -> LeadResponse (see below), status "NEW"
```
`400` on invalid/missing name or email.

### Leads

**`GET /api/leads`** — auth required. Query params (all optional):

| Param         | Type    | Notes                                              |
|---------------|---------|-----------------------------------------------------|
| `status`      | enum    | `NEW\|CONTACTED\|QUALIFIED\|PROPOSAL\|WON\|LOST`     |
| `assignedToId`| number  | filter by assignee                                   |
| `search`      | string  | matches name/email/company, case-insensitive        |
| `page`        | number  | default `0`                                          |
| `pageSize`    | number  | default `20`, max `100`                              |
| `sortBy`      | string  | `createdAt\|updatedAt\|name\|status`, default `createdAt` |
| `sortDir`     | string  | `asc\|desc`, default `desc`                          |

`200 OK`:
```json
{
  "items": [ { "id": 1, "name": "...", "email": "...", "phone": "...", "company": "...",
               "source": "public-form", "status": "NEW", "assignedToId": null,
               "assignedToName": null, "createdAt": "...", "updatedAt": "..." } ],
  "page": 0, "pageSize": 20, "totalItems": 1, "totalPages": 1
}
```
`401` without a token.

**`GET /api/leads/{id}`** → `200` LeadResponse, `404` if not found.

**`POST /api/leads`** — auth required
```json
{ "name": "...", "email": "...", "phone": "...", "company": "...", "source": "referral", "assignedToId": null }
```
`201 Created` → LeadResponse. `403` if a member tries to assign to someone other than
themselves. `400` on validation failure.

**`PATCH /api/leads/{id}`** — auth required. Partial update; any field omitted/`null` is left
unchanged.
```json
{ "status": "CONTACTED", "assignedToId": 3, "unassign": false }
```
`200 OK` → updated LeadResponse. `403` if the actor isn't an admin or the lead's current
owner (see permission table above). `404` if the lead or the target assignee doesn't exist.

**`DELETE /api/leads/{id}`** — admin only → `204 No Content`. `403` for members, `404` if
the lead doesn't exist.

### Notes

**`GET /api/leads/{id}/notes`** → `200` array of notes, newest first. `404` if lead missing.

**`POST /api/leads/{id}/notes`**
```json
{ "body": "Had a great first call." }
```
`201 Created` → note with `id`, `body`, `authorName`, `authorId`, `createdAt`. `400` if body
is blank/too long, `404` if lead missing.

### Activity trail

**`GET /api/leads/{id}/activity`** → `200` array, newest first, each entry:
```json
{ "id": 1, "type": "STATUS_CHANGED", "description": "Status changed from NEW to CONTACTED", "actorName": "Mia Member", "createdAt": "..." }
```
`type` is one of `CREATED | STATUS_CHANGED | ASSIGNED | NOTE_ADDED`.

### Users (admin only)

**`GET /api/users`** → `200` array of `{ id, name, email, role, createdAt }`. `403` for
members.

**`POST /api/users`**
```json
{ "name": "New Rep", "email": "rep@company.com", "password": "at-least-8-chars", "role": "MEMBER" }
```
`201 Created` → created user (no password in response). `409` if email already exists,
`400` on validation failure, `403` for members.

### Error format

Every non-2xx response has this shape:
```json
{ "timestamp": "...", "status": 403, "error": "Forbidden", "message": "...", "path": "/api/leads/5", "details": null }
```
`details` is populated with field-level messages on `400` validation errors.

### Status codes used

`200` OK · `201` Created · `204` No Content (delete) · `400` Bad Request (validation) ·
`401` Unauthorized (missing/invalid token, bad login) · `403` Forbidden (valid token, wrong
role/ownership) · `404` Not Found · `409` Conflict (duplicate email) · `500` unexpected error.

---

## Project layout

```
pom.xml                          Maven build (Spring Boot 3, Java 17)
src/main/java/com/leadplatform/
  config/          Security + CORS config, demo data seeder
  security/        JWT service/filter, UserDetails adapter
  model/           JPA entities + enums
  repository/      Spring Data repositories (+ Specification for lead filtering)
  service/         Business logic & permission rules
  controller/       REST controllers
  dto/             Request/response records
  exception/       ApiException + global @RestControllerAdvice
src/main/resources/application.yml
src/test/java/...  AuthTests, LeadFlowTests (JUnit 5 + MockMvc)
frontend/          React (Vite) SPA
Dockerfile          multi-stage build: frontend -> backend -> slim runtime jar
render.yaml         Render.com blueprint for one-click deploy
```

## Known limitations / next steps

- H2 file DB is fine for a small team demo; swap to Postgres for real multi-instance
  production use (see deployment note above).
- No password-reset flow or email delivery — out of scope for this exercise.
- No rate limiting on the public capture endpoint yet; a real deployment should add one
  (e.g. `bucket4j` or a reverse-proxy rule) to prevent spam submissions.
