# Studyspace — Student Planner

A working Spring Boot / Maven / JDBC application built on the group's original Student Planner interface. Studyspace brings personal assignments, course enrollment, study sessions, and weekly study goals together. All four planner pages load their content from MySQL; signup and login are separate.

## Start everything with Docker

From this directory, with Docker Desktop running:

```sh
docker compose up --build -d
```

Open **http://localhost:8080**. MySQL is available on **localhost:3307**. On the first start, Docker imports `ddl.sql` and `data.sql` into a new, project-specific named volume. Startup may take several minutes while images and Maven dependencies download.

```sh
docker compose ps
docker compose logs app
docker compose stop
```

`stop` preserves your data. Subsequent starts reuse the same data. Editing `ddl.sql` or `data.sql` does not rerun initialization against an existing volume. Use an intentionally fresh database for a fresh import; do not remove your volume if you want to keep your planner changes.

## Run from Maven / VS Code

Requires Java 17 or newer, Maven, and Docker for MySQL.

```sh
docker compose up -d db
mvn spring-boot:run
```

Open http://localhost:8080. If the Compose application is already running, stop only that service first with `docker compose stop app` to free port 8080. The included VS Code launch configuration also starts the application once the database is running.

Compile a runnable JAR:

```sh
mvn clean package
java -jar target/student-planner-0.0.1-SNAPSHOT.jar
```

For a project-local Maven cache, add `-Dmaven.repo.local=.maven-repository` (quote this entire argument in PowerShell).

## Demonstration accounts

| Username | Password |
| --- | --- |
| `alex` | `Studyspace!2026` |
| `maya` | `Studyspace!2026` |
| `jordan` | `Studyspace!2026` |

These are fictional demonstration accounts, each with four courses and their own assignments and sessions. You can also register a new account; enroll in courses before creating assignments or sessions.

The local demonstration database is named `studyspace`, with application user `studyspace` and password `studyspace_demo`. The local MySQL administrator password is `local_root_demo`. These are development defaults. The app uses the application account, not root. Compose binds both services to the local machine.

## Features

- `/dashboard`: assignment counts, overdue/upcoming work, completed study time, weekly goals, course progress, and focus suggestions.
- `/assignments`: create, edit, complete, reopen, and delete your own tasks; filter by course/status, search titles and notes, and paginate results.
- `/courses`: see enrolled-course workload, browse the catalog, enroll, and leave courses. To protect saved work, leaving is blocked while the course has assignments or sessions.
- `/schedule`: browse weeks, see deadlines beside planned study time, create/edit/delete sessions, mark study completed, and adjust weekly goals. Conflicting sessions are rejected, including concurrent bookings.
- `/signup` and `/login`: session authentication with salted PBKDF2 password hashes, request throttling, CSRF tokens, and owner-scoped data access.

All planner dates and times are interpreted in `America/New_York` by default; the timezone is shown in the interface. The calendar contains study sessions and assignment deadlines. Course meeting details are displayed on course cards and are not recurring calendar events.

## Optional Gemini assistant

The app works without an API key. **Build a focus plan** is a deterministic helper based on saved deadlines and estimates; it is not labeled as AI.

To enable the separate AI question box, copy `.env.example` to `.env`, set `GEMINI_API_KEY`, and run `docker compose up -d app`. For Maven, set `GEMINI_API_KEY` in the terminal environment before starting the server (`.env` is loaded by Compose, not Maven). `GEMINI_MODEL` is configurable and defaults to `gemini-3.5-flash-lite`; use a model available to your own account.

The Java server calls the [Gemini REST API](https://aistudio.google.com/api-reference/generate-content/generate-content) directly through the JDK HTTP client. No extra AI SDK is required. [Current model availability](https://aistudio.google.com/docs/models) and account quota vary. A live Gemini response has not been verified without an API key.

The UI explains what is sent when asking AI: the question and the student's next eight task titles, course codes, deadlines, statuses, priorities, and time estimates. Email addresses, passwords, and planner notes are excluded. The assistant is read-only, has a request cooldown and timeout, and cannot execute SQL or change the planner. Responses are rendered as text.

## Database and seed data

`ddl.sql` creates six related tables: `app_user`, `course`, `enrollment`, `assignment`, `study_session`, and `study_goal`. It includes primary and foreign keys, uniqueness, validation constraints, and two query-specific indexes:

- `idx_assignment_user_due (user_id, due_at, id)` for deadline ranges and ordering.
- `idx_session_user_start (user_id, starts_at, id)` for a student's weekly sessions.

All runtime SQL is in `src/main/java/edu/studentplanner/data/Sql.java`, with page-purpose comments. `Database.java` executes these statements with JDBC `PreparedStatement` and bound parameters. Spring manages the connection pool and transactions; there is no ORM.

The committed `data.sql` contains 100 fictional students, 16 course offerings, 400 enrollments, 2,400 assignments, 1,400 study sessions, and 100 weekly goals. Names and course details are synthetic, not an actual university directory. Dates are relative to the week of the initial import. Passwords use distinct random salts. Other than the three demo accounts, generated passwords are random and not retained.

To regenerate the insertion file in a development checkout:

```sh
java tools/GenerateData.java
```

Generation uses only JDK libraries. Planner content uses a fixed random seed; password salts remain random. Regeneration writes `data.sql` and does not modify an existing database.

Password hashing uses JDK `PBKDF2WithHmacSHA256`, 600,000 iterations, 16-byte random salts, and 32-byte hashes. Password comparison uses `MessageDigest.isEqual`. The format records the algorithm and iteration count for future upgrades. See the [OWASP password storage guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html). Session cookies are HttpOnly and SameSite=Strict; enable `COOKIE_SECURE=true` when serving over HTTPS.

## Checks

```sh
mvn test
# With the populated MySQL container running:
mvn -Dplanner.integration=true test
```

The default suite tests password hashing without requiring MySQL. The opt-in integration suite starts the application on a random port and exercises real HTTP requests and MySQL persistence. It creates temporary test users and removes their records afterward. It checks authentication, CSRF, owner isolation, CRUD, filters, aggregates, FK protections, weekly goals, optional-assistant behavior, and simultaneous scheduling conflicts.

`tools/BrowserCheck.java` is an optional development QA helper using Chrome's local debugging protocol and the Jackson libraries already supplied by Spring Boot. It uses a separate browser profile and tests desktop/mobile navigation and planner CRUD. It is not required to build or run the application.

## Technology and scope

Java 17+, Spring Boot 3.3.5, Spring Web, Spring JDBC/HikariCP, MySQL Connector/J 8.0.33 (the Project 2 driver, using its relocated Maven coordinates), MySQL 8.4, Maven, Docker Compose, HTML, CSS, and browser JavaScript. Tests use the starter's JUnit/AssertJ/Mockito dependencies. There are no new client-side frameworks, external fonts, or third-party AI SDKs.

This implementation continues the AI-assisted starter and includes further AI-assisted application code, database design, seed generation, and tests. Team members should review the code and describe their own contributions accurately.

Submission reports and their generation assets are kept locally and excluded from Git. This repository contains the application, database schema and seed data, tests, and startup instructions. Team submission materials are maintained separately.
