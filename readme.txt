STUDYSPACE - STUDENT PLANNER
Term project readme.txt
Prepared December 2, 2026
Submission file list updated December 7, 2026
Repository: https://github.com/Jheel-1/Final-Project
Designated branch: main

GROUP AND INDIVIDUAL CONTRIBUTIONS
Official group name/number: PENDING TEAM CONFIRMATION.
The following names were supplied by the team. Specific contributions have not
been supplied, so no individual work is attributed without confirmation.

Jessica
  Contribution: PENDING TEAM CONFIRMATION.
Jheel
  Contribution: PENDING TEAM CONFIRMATION.
Emily
  Contribution: PENDING TEAM CONFIRMATION.
Vishaka
  Contribution: PENDING TEAM CONFIRMATION.
Thamim
  Contribution: PENDING TEAM CONFIRMATION.

These pending entries must be completed accurately before submission. This text
does not replace the instructor's separate group member contribution form.

PROJECT PURPOSE
Studyspace is a personal academic planner that combines course enrollment,
assignments, weekly study sessions, and study goals. It uses a shared course
catalog while keeping each student's planner private. Its problem domain is
different from the earlier microblogging project.

QUICK START - DOCKER COMPOSE
1. Open Docker Desktop and wait until its engine is running.
2. Open PowerShell in the project directory. On the development machine:
     cd "C:\Users\thami\Documents\Final-Project"
3. Build and start both services:
     docker compose up --build -d
4. Confirm app is Up and db is healthy:
     docker compose ps
5. Visit:
     http://localhost:8080
6. Sign in using one of the test accounts below, or register a new account.
   A new account starts empty: enroll in courses before creating planner items.

Docker imports ddl.sql and data.sql only when the database volume is first
initialized. Startup reuses the existing data. Editing an initialization file
does not apply that change to an already initialized database.

Stop while preserving data:
  docker compose stop

Restart without rebuilding unchanged code:
  docker compose up -d

After changing application code:
  docker compose up --build -d

Troubleshooting:
  docker compose logs --tail=80 app db

If port 8080 is occupied by Project 2 or another app, stop that app first.
The database uses localhost:3307. Do not use docker compose down -v unless
intentionally deleting the saved database volume.

MAVEN / JAVA STARTUP
Requires Java 17 or newer, Maven, and the Docker MySQL service:
  docker compose up -d db
  mvn spring-boot:run

If Compose's app service is already running, free port 8080 first:
  docker compose stop app

Compile a runnable JAR:
  mvn clean package
  java -jar target/student-planner-0.0.1-SNAPSHOT.jar

For the existing project-local dependency cache, add the quoted Maven argument:
  "-Dmaven.repo.local=.maven-repository"

DATABASE CONNECTION DETAILS - LOCAL DEMONSTRATION DEFAULTS
Database name:       studyspace
Application username: studyspace
Application password: studyspace_demo
MySQL host/port from the host computer: localhost:3307
MySQL host/port from the application container: db:3306
Local administrator password: local_root_demo (the app does not use root)

Host/Maven JDBC URL:
  jdbc:mysql://localhost:3307/studyspace?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true

Compose application JDBC URL:
  jdbc:mysql://db:3306/studyspace?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true

Environment overrides: DB_URL, DB_USERNAME, DB_PASSWORD, PORT,
PLANNER_TIME_ZONE, COOKIE_SECURE, GEMINI_API_KEY, GEMINI_MODEL.
Compose passes its listed environment settings to the app; for other overrides,
set them in the process or add them to the app's Compose environment.
Planner times default to America/New_York. The UI displays the timezone.
The published credentials are for the local fictional demo, not a hosted service.

THREE TEST USERNAME / PASSWORD PAIRS
  alex     / Studyspace!2026
  maya     / Studyspace!2026
  jordan   / Studyspace!2026

Each has its own assignments and sessions and is enrolled in four courses.
Passwords are stored as salted PBKDF2 verifiers, not the plaintext values above.

DATABASE-GENERATED USER INTERFACES
/dashboard
  Conditional task counts, overdue/upcoming work, course progress, completed
  study minutes, weekly goal, and read-only focus suggestions.
/assignments
  Joined course/task list, search, filters, 12-row pagination, creation, editing,
  completion/reopening, and deletion of owned assignments.
/courses
  Catalog, enrollment counts/state, enrolled-course progress, enrollment and
  removal. Removal is blocked while saved assignments/sessions depend on it.
/schedule
  Weekly study sessions and assignment deadlines, session CRUD/completion,
  weekly goals, and overlap rejection including concurrent scheduling requests.

Separate /login and /signup pages are not counted as the four required views.
Course meeting descriptions are shown on course cards; recurring class meeting
events are outside the implemented calendar scope.

TECHNOLOGIES AND THIRD-PARTY LIBRARIES
Language/build: Java 17-compatible source; tested with JDK 21.0.12; Maven.
Server: Spring Boot 3.3.5, Spring Web MVC, embedded Tomcat.
Database access: Spring JDBC and HikariCP; MySQL Connector/J 8.0.33.
Database/runtime: MySQL 8.4 / InnoDB; Docker and Docker Compose.
Frontend: HTML, CSS, browser JavaScript; no client-side framework or external font.
Password hashing: JDK javax.crypto and java.security classes.
Optional AI: JDK HttpClient calling the Gemini REST API; no third-party AI SDK.
Tests: Spring Boot test starter, JUnit Jupiter, and its bundled test dependencies.
Documentation: HTML/CSS/SVG exported using local Google Chrome; JDK-only query
export and benchmark tools reuse the existing MySQL driver.

A complete Maven-resolved inventory, including transitive and test dependencies,
is provided in docs/dependencies.txt and appended at the end of this readme.
Licenses and notices supplied by the original library publishers remain
applicable; the inventory does not itself constitute instructor approval.

INSTRUCTOR APPROVAL STATUS
No written-approval email or email title has been supplied for this package.
The assignment permits Spring Boot, built-in Java, client-side JS libraries,
and libraries already included in the Project 2 starter. Spring JDBC and MySQL
Connector/J were in that starter; the current Final-Project starter already
declared Spring Boot's web and test starters. The team must confirm any required
approval for ancillary libraries not covered by those exemptions, including
additional test dependencies, and insert the actual approval email title here
if applicable. Do not infer that permission was received from an installed jar.
Approval email title(s): PENDING TEAM CONFIRMATION / applicability review.

DATA AND DATABASE DESIGN
ddl.sql contains the complete MySQL DDL: six application relations, primary and
alternate keys, composite enrollment foreign keys, domain checks, and two
additional range/order indexes.

data.sql contains fictional generated data:
  app_user 100; course 16; enrollment 400; assignment 2400;
  study_session 1400; study_goal 100.
No real student records were imported. tools/GenerateData.java uses a fixed seed
for planner-content variation and SecureRandom for independent password salts.
Dates are relative to the week of initial import and do not shift on restart.
Regenerate only the insertion file, without modifying the current database:
  java tools/GenerateData.java

db_design.pdf documents the ER model, resulting relations, all 35 distinct wide
relation attributes, functional dependencies, normalization, and the choice of
the final six BCNF fact relations. queries.sql catalogs all 24 runtime statements
with page paths, API routes, purposes, and bind-variable descriptions.

PERFORMANCE
perf.txt records real before/after index measurements from a separate MySQL 8.4
container populated with the same ddl.sql/data.sql files. It includes both index
creation statements, affected queries, bindings, timing distributions, plans,
file hashes, and limitations. No saved application data is changed by this test.
docs/perf-samples.csv retains the 4,000 measured samples.

Reproduce on Windows with Docker, Java 17+, and Maven available:
  powershell -NoProfile -ExecutionPolicy Bypass -File tools/benchmark.ps1

The isolated benchmark uses port 3308, marks its database as a benchmark, and
cleans up its own containers afterward. Its DDL changes occur only there.

SECURITY AND OPTIONAL AI
security.txt describes the actual PBKDF2 password storage, verification, session,
CSRF, request-limiting, ownership, prepared-statement, and output-handling code.
The deterministic Build a focus plan helper works without an API key.

For optional Gemini questions, copy .env.example to .env and set GEMINI_API_KEY.
GEMINI_MODEL is configurable. Compose loads .env; Maven does not automatically
load it, so set environment variables before Maven startup. Never commit a key.
The question UI explains which task fields are sent to Google; the assistant
cannot execute SQL or modify planner data. A live provider response remains
unverified without an API key. The app remains usable without the AI feature.

VERIFICATION
Run the default no-database test:
  mvn test

With the populated database running, run real-MySQL HTTP integration tests:
  mvn "-Dplanner.integration=true" test

The application baseline passed 9 automated tests and desktop/mobile browser
workflows. These checks cover authentication, CSRF, privacy, task/session CRUD,
filters, aggregate results, weekly goals, FK protections, and booking conflicts.
The documentation-only work validates its exported SQL against Sql.java, checks
PDF pagination/layout, and records reproducible performance evidence.

REPORT SOURCES AND REGENERATION
Editable report sources: docs/prelim.html, docs/db_design.html, docs/report.css,
docs/er-diagram.svg. Rebuild PDFs:
  powershell -NoProfile -ExecutionPolicy Bypass -File tools/build-reports.ps1

Export the exact query catalog:
  javac -encoding UTF-8 -d .local/doc-classes src/main/java/edu/studentplanner/data/Sql.java
  java --class-path .local/doc-classes tools/GenerateQueries.java

SUBMISSION STATUS
Included: prelim.pdf, db_design.pdf, readme.txt, perf.txt, queries.sql,
security.txt, datasource.txt, ddl.sql, data.sql, working application source,
and supporting report sources and tools.
Still required separately: demo video and the instructor's group member
contribution form. Confirm the pending group/contribution/approval entries
above before submitting.

AI DISCLOSURE
The application improvements, database work, seed
generator, tests, documentation, and benchmark/report helpers were prepared with
AI assistance. This readme does not attribute that work to individual students.
The team must review the implementation, verify its explanations, and state
actual individual contributions accurately.

COMPLETE RESOLVED MAVEN DEPENDENCY INVENTORY
Generated by: mvn dependency:list -DoutputFile=docs/dependencies.txt -Dsort=true
Format: groupId:artifactId:type:version:scope, followed by Java module information.


The following files have been resolved:
   ch.qos.logback:logback-classic:jar:1.5.11:compile -- module ch.qos.logback.classic
   ch.qos.logback:logback-core:jar:1.5.11:compile -- module ch.qos.logback.core
   com.fasterxml.jackson.core:jackson-annotations:jar:2.17.2:compile -- module com.fasterxml.jackson.annotation
   com.fasterxml.jackson.core:jackson-core:jar:2.17.2:compile -- module com.fasterxml.jackson.core
   com.fasterxml.jackson.core:jackson-databind:jar:2.17.2:compile -- module com.fasterxml.jackson.databind
   com.fasterxml.jackson.datatype:jackson-datatype-jdk8:jar:2.17.2:compile -- module com.fasterxml.jackson.datatype.jdk8
   com.fasterxml.jackson.datatype:jackson-datatype-jsr310:jar:2.17.2:compile -- module com.fasterxml.jackson.datatype.jsr310
   com.fasterxml.jackson.module:jackson-module-parameter-names:jar:2.17.2:compile -- module com.fasterxml.jackson.module.paramnames
   com.jayway.jsonpath:json-path:jar:2.9.0:test -- module json.path [auto]
   com.mysql:mysql-connector-j:jar:8.0.33:runtime -- module mysql.connector.j (auto)
   com.vaadin.external.google:android-json:jar:0.0.20131108.vaadin1:test -- module android.json (auto)
   com.zaxxer:HikariCP:jar:5.1.0:compile -- module com.zaxxer.hikari
   io.micrometer:micrometer-commons:jar:1.13.6:compile -- module micrometer.commons [auto]
   io.micrometer:micrometer-observation:jar:1.13.6:compile -- module micrometer.observation [auto]
   jakarta.activation:jakarta.activation-api:jar:2.1.3:test -- module jakarta.activation
   jakarta.annotation:jakarta.annotation-api:jar:2.1.1:compile -- module jakarta.annotation
   jakarta.xml.bind:jakarta.xml.bind-api:jar:4.0.2:test -- module jakarta.xml.bind
   net.bytebuddy:byte-buddy-agent:jar:1.14.19:test -- module net.bytebuddy.agent
   net.bytebuddy:byte-buddy:jar:1.14.19:test -- module net.bytebuddy
   net.minidev:accessors-smart:jar:2.5.1:test -- module accessors.smart (auto)
   net.minidev:json-smart:jar:2.5.1:test -- module json.smart (auto)
   org.apache.logging.log4j:log4j-api:jar:2.23.1:compile -- module org.apache.logging.log4j
   org.apache.logging.log4j:log4j-to-slf4j:jar:2.23.1:compile -- module org.apache.logging.log4j.to.slf4j
   org.apache.tomcat.embed:tomcat-embed-core:jar:10.1.31:compile -- module org.apache.tomcat.embed.core
   org.apache.tomcat.embed:tomcat-embed-el:jar:10.1.31:compile -- module org.apache.tomcat.embed.el
   org.apache.tomcat.embed:tomcat-embed-websocket:jar:10.1.31:compile -- module org.apache.tomcat.embed.websocket
   org.apiguardian:apiguardian-api:jar:1.1.2:test -- module org.apiguardian.api
   org.assertj:assertj-core:jar:3.25.3:test -- module org.assertj.core
   org.awaitility:awaitility:jar:4.2.2:test -- module awaitility (auto)
   org.hamcrest:hamcrest:jar:2.2:test -- module org.hamcrest [auto]
   org.junit.jupiter:junit-jupiter-api:jar:5.10.5:test -- module org.junit.jupiter.api
   org.junit.jupiter:junit-jupiter-engine:jar:5.10.5:test -- module org.junit.jupiter.engine
   org.junit.jupiter:junit-jupiter-params:jar:5.10.5:test -- module org.junit.jupiter.params
   org.junit.jupiter:junit-jupiter:jar:5.10.5:test -- module org.junit.jupiter
   org.junit.platform:junit-platform-commons:jar:1.10.5:test -- module org.junit.platform.commons
   org.junit.platform:junit-platform-engine:jar:1.10.5:test -- module org.junit.platform.engine
   org.mockito:mockito-core:jar:5.11.0:test -- module org.mockito [auto]
   org.mockito:mockito-junit-jupiter:jar:5.11.0:test -- module org.mockito.junit.jupiter [auto]
   org.objenesis:objenesis:jar:3.3:test -- module org.objenesis [auto]
   org.opentest4j:opentest4j:jar:1.3.0:test -- module org.opentest4j
   org.ow2.asm:asm:jar:9.6:test -- module org.objectweb.asm
   org.skyscreamer:jsonassert:jar:1.5.3:test -- module jsonassert (auto)
   org.slf4j:jul-to-slf4j:jar:2.0.16:compile -- module jul.to.slf4j
   org.slf4j:slf4j-api:jar:2.0.16:compile -- module org.slf4j
   org.springframework.boot:spring-boot-autoconfigure:jar:3.3.5:compile -- module spring.boot.autoconfigure [auto]
   org.springframework.boot:spring-boot-starter-jdbc:jar:3.3.5:compile -- module spring.boot.starter.jdbc [auto]
   org.springframework.boot:spring-boot-starter-json:jar:3.3.5:compile -- module spring.boot.starter.json [auto]
   org.springframework.boot:spring-boot-starter-logging:jar:3.3.5:compile -- module spring.boot.starter.logging [auto]
   org.springframework.boot:spring-boot-starter-test:jar:3.3.5:test -- module spring.boot.starter.test [auto]
   org.springframework.boot:spring-boot-starter-tomcat:jar:3.3.5:compile -- module spring.boot.starter.tomcat [auto]
   org.springframework.boot:spring-boot-starter-web:jar:3.3.5:compile -- module spring.boot.starter.web [auto]
   org.springframework.boot:spring-boot-starter:jar:3.3.5:compile -- module spring.boot.starter [auto]
   org.springframework.boot:spring-boot-test-autoconfigure:jar:3.3.5:test -- module spring.boot.test.autoconfigure [auto]
   org.springframework.boot:spring-boot-test:jar:3.3.5:test -- module spring.boot.test [auto]
   org.springframework.boot:spring-boot:jar:3.3.5:compile -- module spring.boot [auto]
   org.springframework:spring-aop:jar:6.1.14:compile -- module spring.aop [auto]
   org.springframework:spring-beans:jar:6.1.14:compile -- module spring.beans [auto]
   org.springframework:spring-context:jar:6.1.14:compile -- module spring.context [auto]
   org.springframework:spring-core:jar:6.1.14:compile -- module spring.core [auto]
   org.springframework:spring-expression:jar:6.1.14:compile -- module spring.expression [auto]
   org.springframework:spring-jcl:jar:6.1.14:compile -- module spring.jcl [auto]
   org.springframework:spring-jdbc:jar:6.1.14:compile -- module spring.jdbc [auto]
   org.springframework:spring-test:jar:6.1.14:test -- module spring.test [auto]
   org.springframework:spring-tx:jar:6.1.14:compile -- module spring.tx [auto]
   org.springframework:spring-web:jar:6.1.14:compile -- module spring.web [auto]
   org.springframework:spring-webmvc:jar:6.1.14:compile -- module spring.webmvc [auto]
   org.xmlunit:xmlunit-core:jar:2.9.1:test -- module org.xmlunit [auto]
   org.yaml:snakeyaml:jar:2.2:compile -- module org.yaml.snakeyaml
