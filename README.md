# EnrollHub API

[![build](https://github.com/Ga-lib/enrollhub/actions/workflows/build.yml/badge.svg)](https://github.com/Ga-lib/enrollhub/actions/workflows/build.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 3](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![License: MIT](https://img.shields.io/badge/license-MIT-green)

**A course enrollment system: a Spring Boot REST API with a built-in web app.** Students browse the catalogue and enroll. The API enforces the real-world rules: **prerequisites, seat limits with an automatic waitlist, timetable clashes and a credit limit per term**. Instructors grade their students, and students get a timetable and a GPA transcript.

Built with **Spring Boot 3, Spring Security (JWT), Spring Data JPA, Flyway and PostgreSQL**, documented with OpenAPI/Swagger, covered by integration tests and shipped with Docker. A lightweight web client (plain HTML, CSS and JavaScript, no build step) is served by the same app.

![Course catalogue](docs/ui-catalogue.jpg)

## Live demo

**<https://enrollhub.onrender.com>** · API docs: <https://enrollhub.onrender.com/swagger-ui.html>

Use the **Student**, **Instructor** or **Admin** button on the sign-in page. It runs on a free hosting plan: after
15 minutes without visitors it sleeps, so the first request takes about a minute, and the in-memory demo data
starts fresh each time.

## Highlights

| | |
|---|---|
| **Enrollment rules** | Course must be open · no duplicates · prerequisites passed (F doesn't count) · max 18 credits per term · no weekly time clash · full course → **waitlist** |
| **Fair waitlist** | First come, first served. When a seat frees up (a drop, or a capacity increase), the next student is promoted automatically. |
| **No overselling** | Seat counting runs under a **pessimistic row lock** (`SELECT … FOR UPDATE`), so two students can never take the last seat at the same time. Course edits use **optimistic locking** (`@Version`). |
| **Security** | Stateless **JWT** (HS256) using Spring Security's own resource server, **BCrypt** passwords, role-based access (`ADMIN`, `INSTRUCTOR`, `STUDENT`) and ownership checks (only *your* instructor can grade you; only you can drop your course). |
| **Clean errors** | Every error is an **RFC 9457 Problem Detail** with a stable machine-readable `code` (e.g. `SCHEDULE_CLASH`, `PREREQUISITES_NOT_MET`) and per-field validation messages. |
| **Database** | Versioned **Flyway** migrations, constraints and indexes. H2 (PostgreSQL mode) for zero-setup dev and tests; PostgreSQL in Docker. |
| **Docs & ops** | Swagger UI, Actuator health checks, multi-stage Dockerfile (non-root user), Docker Compose, GitHub Actions CI. |

## Web app

Open **http://localhost:8080** and pick a demo account. The web client only calls the public REST API, so everything it shows (seat counts, waitlist positions, error codes) comes straight from the backend.

| Student: weekly timetable | Student: transcript and GPA |
|---|---|
| ![Timetable](docs/ui-timetable.jpg) | ![Transcript](docs/ui-transcript.jpg) |

| Instructor: roster with grading | Sign in |
|---|---|
| ![Roster](docs/ui-roster.jpg) | ![Login](docs/ui-login.jpg) |

- **Students** browse the catalogue, enroll or join a waitlist, drop courses, and see their timetable and transcript.
- **Instructors** see their own courses, open rosters (with waitlist positions) and record grades.
- **Admins** open, close or archive courses and see every roster.

## Quick start

**Option A: zero setup (in-memory database)** — JDK 17+:

```bash
mvn spring-boot:run           # or press Run in your IDE (main class: EnrollHubApplication)
```

**Option B: with PostgreSQL** — Docker only:

```bash
docker compose up --build
```

Then open **http://localhost:8080** for the web app, or **http://localhost:8080/swagger-ui.html** for the interactive API docs.

Demo data is loaded on the first start:

| Role | Email | Password |
|---|---|---|
| Admin | `admin@enrollhub.dev` | `Admin#123` |
| Instructor | `instructor@enrollhub.dev` | `Teach#123` |
| Student | `student@enrollhub.dev` | `Student#123` |

![Swagger UI](docs/swagger-overview.jpg)

In Swagger: call **POST /api/auth/login**, copy `accessToken`, click **Authorize** and paste it.

## Try the rules in 60 seconds

```bash
# log in as the demo student (Nadia passed CSE115 and MAT120 last term)
TOKEN=$(curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"student@enrollhub.dev","password":"Student#123"}' | jq -r .accessToken)

# CSE215 (needs CSE115): enrolled
curl -s -X POST localhost:8080/api/courses/3/enrollments -H "Authorization: Bearer $TOKEN" | jq .status
# CSE225 has 3 seats, all taken: waitlisted, position 1
curl -s -X POST localhost:8080/api/courses/4/enrollments -H "Authorization: Bearer $TOKEN" | jq '{status, waitlistPosition}'
# ENG102 overlaps CSE225 on Mon/Wed: 409 SCHEDULE_CLASH
curl -s -X POST localhost:8080/api/courses/7/enrollments -H "Authorization: Bearer $TOKEN" | jq '{code, detail}'
# CSE311 needs CSE225, not passed yet: 409 PREREQUISITES_NOT_MET
curl -s -X POST localhost:8080/api/courses/5/enrollments -H "Authorization: Bearer $TOKEN" | jq '{code, detail}'
```

Example error, as it appears in Swagger:

![SCHEDULE_CLASH response in Swagger UI](docs/swagger-schedule-clash.png)

The same response as JSON:

```json
{
  "type": "https://enrollhub.dev/problems/schedule-clash",
  "title": "Conflict",
  "status": 409,
  "detail": "ENG102 clashes with CSE225 (MON/WED 13:00-14:30).",
  "code": "SCHEDULE_CLASH"
}
```

The same flow is also in [`requests.http`](requests.http) for IntelliJ / VS Code.

## API

| Method | Endpoint | Who | What |
|---|---|---|---|
| POST | `/api/auth/register` | anyone | Create a student account, returns a JWT |
| POST | `/api/auth/login` | anyone | Email + password → JWT |
| GET | `/api/courses?term=&status=&q=&page=&size=&sort=` | anyone | Search the catalogue (paged) |
| GET | `/api/courses/{id}` | anyone | Details with live seat and waitlist counts |
| POST | `/api/courses` | admin | Create a course |
| PUT | `/api/courses/{id}` | admin | Update (raising capacity promotes the waitlist) |
| PATCH | `/api/courses/{id}/status` | admin | `OPEN` / `CLOSED` / `ARCHIVED` |
| DELETE | `/api/courses/{id}` | admin | Only if it has no enrollments |
| GET | `/api/courses/{id}/roster` | admin, its instructor | Enrolled + waitlisted students |
| POST | `/api/courses/{id}/enrollments` | student | Enroll (or join the waitlist) |
| DELETE | `/api/enrollments/{id}` | the student, admin | Drop; promotes the next waitlisted student |
| PUT | `/api/enrollments/{id}/grade` | its instructor, admin | Record a final grade (A–F) |
| GET | `/api/me/enrollments` | student | My enrollments |
| GET | `/api/me/schedule?term=` | student | My weekly timetable |
| GET | `/api/me/transcript` | student | Completed courses, credits, credit-weighted GPA |
| GET / POST | `/api/users` | admin | List users / create instructor or admin accounts |

## Architecture

Package-by-feature, with business rules in services and thin controllers:

```
dev.galib.enrollhub
├── auth/          register & login → JWT
├── security/      SecurityConfig (resource server, roles), TokenService, CurrentUser
├── course/        Course entity, TimeSlot value object, catalogue search (JPA Specifications), admin CRUD
├── enrollment/    EnrollmentService (all rules), waitlist, grades, timetable, transcript
├── user/          User entity, admin user management
├── common/        RFC 9457 error handling, paging DTO, domain exceptions
└── config/        OpenAPI, demo data seeder

src/main/resources/static/   web client (index.html + assets/app.js, app.css)
```

```mermaid
flowchart LR
    C[Web app / Swagger] -->|JWT| F[Spring Security<br/>resource server]
    F --> R[REST controllers<br/>validation]
    R --> S[Services<br/>enrollment rules · locking]
    S --> J[Spring Data JPA]
    J --> D[(PostgreSQL / H2<br/>Flyway migrations)]
```

```mermaid
erDiagram
    USERS ||--o{ COURSES : teaches
    USERS ||--o{ ENROLLMENTS : has
    COURSES ||--o{ ENROLLMENTS : has
    COURSES }o--o{ COURSES : "requires (prerequisites)"
    ENROLLMENTS {
        string status "ENROLLED | WAITLISTED | DROPPED | COMPLETED"
        string grade "A-F"
    }
```

Design decisions:

- **Rules in one place.** `EnrollmentService` holds every enrollment rule, so controllers stay thin and the rules are easy to read and test.
- **Locking where it matters.** A pessimistic lock on the course row during enroll/drop prevents overselling. Optimistic `@Version` locking protects admin edits.
- **DTOs only at the edge.** Entities never leave the service layer (`open-in-view: false`), which avoids lazy-loading surprises and accidental data leaks.
- **The token subject is the user id**, so changing an email doesn't change who a token belongs to. Self-registration can only create students.
- **Login takes the same time for unknown emails**, to avoid leaking which accounts exist.

## Tests

```bash
mvn verify
```

The integration tests run every endpoint through **MockMvc with real Spring Security, real JWTs and a real database**, rolled back after each test. They cover the waitlist and promotion on drop or capacity increase, prerequisites (including a failing grade), timetable clashes (including back-to-back classes being allowed), the credit limit, closed courses, duplicates, role and ownership checks, validation errors, the GPA calculation and 401/403/404 responses. There are also unit tests for the time-slot clash logic. CI runs them on every push and builds the Docker image.

## Configuration

| Property / env var | Default | Notes |
|---|---|---|
| `APP_JWT_SECRET` | demo key | base64, ≥ 32 bytes. **Always set in production.** |
| `app.jwt.ttl` | `2h` | token lifetime |
| `app.enrollment.max-credits-per-term` | `18` | |
| `app.seed-demo-data` | `true` | loads demo users and courses into an empty database |
| `SPRING_PROFILES_ACTIVE=postgres` + `DB_URL`, `DB_USER`, `DB_PASSWORD` | – | use PostgreSQL |

## Roadmap

- Refresh tokens and logout (token revocation list)
- Add/drop deadlines per term
- Email notification when promoted from the waitlist
- Testcontainers tests against real PostgreSQL

## License

MIT © Wakib
