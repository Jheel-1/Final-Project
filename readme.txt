STUDYSPACE - STUDENT PLANNER
Final project readme.txt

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
catalog while keeping each student's planner private. 

HOW TO RUN THE APPLICATION

Requirement: Docker with Docker Compose installed and running.
Java and Maven do not need to be installed separately.

1. Download or extract the complete project.

2. Open a terminal in the project folder containing compose.yaml. (change directory)

3. Run:
   docker compose up --build -d

   The first startup builds the application and automatically
   creates and populates the MySQL database.

4. After startup finishes, open:
   http://localhost:8080

5. Sign in:
   Username: alex
   Password: Studyspace!2026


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
