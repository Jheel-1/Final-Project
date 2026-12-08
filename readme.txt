STUDYSPACE - STUDENT PLANNER
Final project readme.txt
Prepared December 2, 2026
Submission file list updated December 8, 2026

GROUP 8 CONTRIBUTIONS

Jessica
  Contribution: Connecting app to MySQL, queries.txt, db_design, demo video
Jheel
  Contribution: Planner Features, readme.txt, security.txt, demo video
Emily
  Contribution: db_design, Create and populate database, prelim.txt, demo video
Vishaka
  Contribution: ddl.sql, Design database, perf.txt, demo video
Thamim
  Contribution: security.txt, Planner features, Sign up and Login, demo video

PROJECT PURPOSE
Studyspace is a personal academic planner that combines course enrollment,
assignments, weekly study sessions, and study goals. It uses a shared course
catalog while keeping each student's planner private. Its problem domain is
different from the earlier microblogging project.

HOW TO START
1. Open Docker Desktop and wait until its engine is running.
2. Open PowerShell in the project directory.
3.  In the VS Code terminal run `mvn spring-boot:run`, or choose 'Run Without Debugging'.
5. Visit: http://localhost:8080
6. Sign in using one of the test accounts below, or register a new account.
   A new account starts empty: enroll in courses before creating planner items.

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

DATABASE CONNECTION DETAILS - LOCAL DEMONSTRATION DEFAULTS
Database name:       studyspace
Application username: studyspace
Application password: studyspace_demo


THREE TEST USERNAME / PASSWORD PAIRS
  alex     / Studyspace!2026
  maya     / Studyspace!2026
  jordan   / Studyspace!2026


AI DISCLOSURE
We used AI to help create the intial application setup, project structure, and limited debugging help. 
