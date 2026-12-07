-- STUDYSPACE: COMPLETE APPLICATION SQL CATALOG
-- Generated from src/main/java/edu/studentplanner/data/Sql.java by tools/GenerateQueries.java.
-- All 24 independent runtime statements are documented, including transaction-lock SQL.
-- Question marks are JDBC PreparedStatement placeholders, not executable SQL literals.
-- This is a reference catalog, NOT a batch migration to run against the database.
-- user ID always comes from the authenticated server session, never a submitted owner ID.
-- Search escapes ! as !!, % as !%, and _ as !_ before surrounding the text with %.
-- Aggregate/join examples: STATS, MY_COURSES, CATALOG, ASSIGNMENTS, UPCOMING,
-- SESSIONS, DEADLINES, STUDY_TOTALS. DDL/seed/benchmark SQL is documented separately.

-- Q01 / LOGIN
-- Purpose: Look up a student by canonical username; compare the stored hash on the server.
-- Page URL: /login
-- API: POST /api/auth/login
-- Bindings: 1: lower-case username
SELECT id, username, email, display_name AS displayName, password_hash FROM app_user WHERE username = ?;

-- Q02 / SIGNUP
-- Purpose: Register a student with a salted password hash; database uniqueness prevents duplicate usernames/emails.
-- Page URL: /signup
-- API: POST /api/auth/signup
-- Bindings: 1: username; 2: email; 3: display name; 4: encoded PBKDF2 hash (never plaintext)
INSERT INTO app_user(username,email,display_name,password_hash) VALUES (?,?,?,?);

-- Q03 / LOCK_USER
-- Purpose: Lock the authenticated student's row inside a transaction so concurrent schedule changes serialize.
-- Page URL: /schedule
-- API: POST /api/sessions; PUT/DELETE /api/sessions/{id}
-- Bindings: 1: authenticated user ID; lock held until transaction completion
SELECT id FROM app_user WHERE id = ? FOR UPDATE;

-- Q04 / STATS
-- Purpose: Aggregate total/completed/open/overdue/upcoming assignments and remaining estimated work for one student.
-- Page URL: /dashboard
-- API: GET /api/dashboard
-- Bindings: 1: current planner-local time; 2: same current time; 3: current time + 7 days; 4: authenticated user ID
SELECT COUNT(*) AS total, COALESCE(SUM(status = 'DONE'),0) AS done,
       COALESCE(SUM(status <> 'DONE'),0) AS open,
       COALESCE(SUM(status <> 'DONE' AND due_at < ?),0) AS overdue,
       COALESCE(SUM(status <> 'DONE' AND due_at >= ? AND due_at < ?),0) AS dueSoon,
       COALESCE(SUM(CASE WHEN status <> 'DONE' THEN estimated_minutes ELSE 0 END),0) AS remainingMinutes
FROM assignment WHERE user_id = ?;

-- Q05 / MY_COURSES
-- Purpose: Join enrollment and courses to personal assignments; aggregate completion, remaining work, and the next deadline while retaining empty courses.
-- Page URL: /dashboard; /courses; course selectors on /assignments and /schedule
-- API: GET /api/dashboard; GET /api/courses
-- Bindings: 1: authenticated user ID
SELECT c.*, COUNT(a.id) AS assignmentCount,
       COALESCE(SUM(a.status = 'DONE'),0) AS doneCount,
       COALESCE(SUM(CASE WHEN a.status <> 'DONE' THEN a.estimated_minutes ELSE 0 END),0) AS remainingMinutes,
       MIN(CASE WHEN a.status <> 'DONE' THEN a.due_at END) AS nextDue
FROM enrollment e JOIN course c ON c.id = e.course_id
LEFT JOIN assignment a ON a.course_id = e.course_id AND a.user_id = e.user_id
WHERE e.user_id = ? GROUP BY c.id ORDER BY c.code;

-- Q06 / CATALOG
-- Purpose: List course offerings, the current student's enrollment state, and aggregate enrollment counts without exposing student identities.
-- Page URL: /courses
-- API: GET /api/courses
-- Bindings: 1: authenticated user ID
SELECT c.*, (e.user_id IS NOT NULL) AS enrolled,
       (SELECT COUNT(*) FROM enrollment all_e WHERE all_e.course_id = c.id) AS enrollmentCount
FROM course c LEFT JOIN enrollment e ON e.course_id = c.id AND e.user_id = ? ORDER BY c.code;

-- Q07 / ENROLL
-- Purpose: Enroll the current student in a catalog course; the composite PK prevents duplicates.
-- Page URL: /courses
-- API: POST /api/courses/{id}/enrollment
-- Bindings: 1: authenticated user ID; 2: selected course ID
INSERT INTO enrollment(user_id,course_id) VALUES (?,?);

-- Q08 / UNENROLL
-- Purpose: Leave an enrolled course; FK constraints reject removal while assignments or sessions still reference the enrollment.
-- Page URL: /courses
-- API: DELETE /api/courses/{id}/enrollment
-- Bindings: 1: authenticated user ID; 2: selected course ID
DELETE FROM enrollment WHERE user_id = ? AND course_id = ?;

-- Q09 / ASSIGNMENTS
-- Purpose: Retrieve joined assignment/course details using status/course/text filters and stable 12-row pagination.
-- Page URL: /assignments
-- API: GET /api/assignments
-- Bindings: 1: user ID; 2-3: status or empty string; 4-5: course ID or 0; 6: raw search text or empty string; 7-8: escaped LIKE pattern; 9: page size 12; 10: (page - 1) * 12
SELECT a.*, c.code AS courseCode, c.title AS courseTitle, c.color AS courseColor
FROM assignment a JOIN course c ON c.id = a.course_id
WHERE a.user_id = ? AND (? = '' OR a.status = ?) AND (? = 0 OR a.course_id = ?)
  AND (? = '' OR a.title LIKE ? ESCAPE '!' OR a.notes LIKE ? ESCAPE '!')
ORDER BY a.due_at, a.id LIMIT ? OFFSET ?;

-- Q10 / ASSIGNMENT_COUNT
-- Purpose: Count the same filtered assignment set to display pagination totals.
-- Page URL: /assignments
-- API: GET /api/assignments
-- Bindings: 1-8: same filter bindings as ASSIGNMENTS
SELECT COUNT(*) AS total FROM assignment a
WHERE a.user_id = ? AND (? = '' OR a.status = ?) AND (? = 0 OR a.course_id = ?)
  AND (? = '' OR a.title LIKE ? ESCAPE '!' OR a.notes LIKE ? ESCAPE '!');

-- Q11 / UPCOMING
-- Purpose: Join the earliest eight unfinished personal assignments with course labels for next actions and read-only planning assistance.
-- Page URL: /dashboard
-- API: GET /api/dashboard; GET /api/assistant/focus; POST /api/assistant/ask
-- Bindings: 1: authenticated user ID
SELECT a.*, c.code AS courseCode, c.color AS courseColor FROM assignment a
JOIN course c ON c.id = a.course_id
WHERE a.user_id = ? AND a.status <> 'DONE' ORDER BY a.due_at, a.id LIMIT 8;

-- Q12 / ADD_ASSIGNMENT
-- Purpose: Create a personal assignment for an enrolled course and return its generated ID.
-- Page URL: /assignments; /dashboard
-- API: POST /api/assignments
-- Bindings: 1: user ID; 2: course ID; 3: title; 4: notes; 5: due datetime; 6: priority; 7: status; 8: estimated minutes
INSERT INTO assignment(user_id,course_id,title,notes,due_at,priority,status,estimated_minutes) VALUES (?,?,?,?,?,?,?,?);

-- Q13 / EDIT_ASSIGNMENT
-- Purpose: Edit assignment fields only when the assignment belongs to the authenticated student.
-- Page URL: /assignments
-- API: PUT /api/assignments/{id}
-- Bindings: 1: course ID; 2: title; 3: notes; 4: due datetime; 5: priority; 6: status; 7: estimated minutes; 8: assignment ID; 9: user ID
UPDATE assignment SET course_id=?,title=?,notes=?,due_at=?,priority=?,status=?,estimated_minutes=? WHERE id=? AND user_id=?;

-- Q14 / ASSIGNMENT_STATUS
-- Purpose: Complete, reopen, or otherwise update the status of an owned assignment.
-- Page URL: /assignments; /dashboard
-- API: PATCH /api/assignments/{id}/status
-- Bindings: 1: TODO, IN_PROGRESS, or DONE; 2: assignment ID; 3: user ID
UPDATE assignment SET status=? WHERE id=? AND user_id=?;

-- Q15 / DELETE_ASSIGNMENT
-- Purpose: Delete an assignment owned by the authenticated student.
-- Page URL: /assignments
-- API: DELETE /api/assignments/{id}
-- Bindings: 1: assignment ID; 2: user ID
DELETE FROM assignment WHERE id=? AND user_id=?;

-- Q16 / SESSIONS
-- Purpose: Join a student's sessions to their courses for the selected week, ordered by start time and ID.
-- Page URL: /schedule
-- API: GET /api/schedule
-- Bindings: 1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive
SELECT s.*, c.code AS courseCode, c.color AS courseColor FROM study_session s
JOIN course c ON c.id=s.course_id
WHERE s.user_id=? AND s.starts_at >= ? AND s.starts_at < ? ORDER BY s.starts_at,s.id;

-- Q17 / DEADLINES
-- Purpose: Join a student's assignment deadlines with course display information for the selected week.
-- Page URL: /schedule
-- API: GET /api/schedule
-- Bindings: 1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive
SELECT a.id,a.title,a.due_at,a.status,c.code AS courseCode,c.color AS courseColor
FROM assignment a JOIN course c ON c.id=a.course_id
WHERE a.user_id=? AND a.due_at >= ? AND a.due_at < ? ORDER BY a.due_at,a.id;

-- Q18 / STUDY_TOTALS
-- Purpose: Aggregate planned minutes, completed minutes, and session count for one student's week.
-- Page URL: /dashboard; /schedule
-- API: GET /api/dashboard; GET /api/schedule
-- Bindings: 1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive
SELECT COALESCE(SUM(duration_minutes),0) AS plannedMinutes,
  COALESCE(SUM(CASE WHEN completed THEN duration_minutes ELSE 0 END),0) AS completedMinutes,
  COUNT(*) AS sessionCount FROM study_session WHERE user_id=? AND starts_at >= ? AND starts_at < ?;

-- Q19 / OVERLAP
-- Purpose: Find any overlapping session after LOCK_USER; strict interval comparisons allow adjacent sessions.
-- Page URL: /schedule
-- API: POST /api/sessions; PUT /api/sessions/{id}
-- Bindings: 1: user ID; 2: edited session ID, or 0 when creating; 3: proposed end datetime; 4: proposed start datetime
SELECT id FROM study_session WHERE user_id=? AND id<>? AND starts_at < ?
  AND TIMESTAMPADD(MINUTE,duration_minutes,starts_at) > ? LIMIT 1;

-- Q20 / ADD_SESSION
-- Purpose: Create a study session for an enrolled course within the schedule transaction.
-- Page URL: /schedule
-- API: POST /api/sessions
-- Bindings: 1: user ID; 2: course ID; 3: title; 4: start datetime; 5: duration minutes; 6: completed boolean; 7: notes
INSERT INTO study_session(user_id,course_id,title,starts_at,duration_minutes,completed,notes) VALUES (?,?,?,?,?,?,?);

-- Q21 / EDIT_SESSION
-- Purpose: Edit or mark completed an owned session after overlap validation in the same transaction.
-- Page URL: /schedule
-- API: PUT /api/sessions/{id}
-- Bindings: 1: course ID; 2: title; 3: start datetime; 4: duration minutes; 5: completed boolean; 6: notes; 7: session ID; 8: user ID
UPDATE study_session SET course_id=?,title=?,starts_at=?,duration_minutes=?,completed=?,notes=? WHERE id=? AND user_id=?;

-- Q22 / DELETE_SESSION
-- Purpose: Delete an owned study session while holding the student's scheduling lock.
-- Page URL: /schedule
-- API: DELETE /api/sessions/{id}
-- Bindings: 1: session ID; 2: user ID
DELETE FROM study_session WHERE id=? AND user_id=?;

-- Q23 / GOAL
-- Purpose: Read the current student's goal for a normalized Monday week; absent goals are represented as unset in the UI.
-- Page URL: /dashboard; /schedule
-- API: GET /api/dashboard; GET /api/schedule; PUT /api/goal
-- Bindings: 1: user ID; 2: Monday week-start date
SELECT id,week_start AS weekStart,target_minutes AS targetMinutes FROM study_goal WHERE user_id=? AND week_start=?;

-- Q24 / SAVE_GOAL
-- Purpose: Insert or update a weekly target using the unique (user_id, week_start) key.
-- Page URL: /dashboard; /schedule
-- API: PUT /api/goal
-- Bindings: 1: user ID; 2: Monday week-start date; 3-4: same target minutes
INSERT INTO study_goal(user_id,week_start,target_minutes) VALUES (?,?,?) ON DUPLICATE KEY UPDATE target_minutes=?;
