package edu.studentplanner.data;

/** Fixed SQL text only; all variable values are JDBC parameters. */
public final class Sql {
    private Sql() {}
    // /login: authenticate by canonical username. Password hash never leaves the server.
    public static final String LOGIN = "SELECT id, username, email, display_name AS displayName, password_hash FROM app_user WHERE username = ?";
    // /signup: register a student; UNIQUE constraints arbitrate concurrent registrations.
    public static final String SIGNUP = "INSERT INTO app_user(username,email,display_name,password_hash) VALUES (?,?,?,?)";
    // /schedule: serialize schedule mutations for one student, preventing overlapping concurrent bookings.
    public static final String LOCK_USER = "SELECT id FROM app_user WHERE id = ? FOR UPDATE";
    // /dashboard: aggregate task workload without multiplying assignment/session joins.
    public static final String STATS = """
        SELECT COUNT(*) AS total, COALESCE(SUM(status = 'DONE'),0) AS done,
               COALESCE(SUM(status <> 'DONE'),0) AS open,
               COALESCE(SUM(status <> 'DONE' AND due_at < ?),0) AS overdue,
               COALESCE(SUM(status <> 'DONE' AND due_at >= ? AND due_at < ?),0) AS dueSoon,
               COALESCE(SUM(CASE WHEN status <> 'DONE' THEN estimated_minutes ELSE 0 END),0) AS remainingMinutes
        FROM assignment WHERE user_id = ?
        """;
    // /dashboard and /courses: course enrollment, progress, next deadline, and estimated workload.
    public static final String MY_COURSES = """
        SELECT c.*, COUNT(a.id) AS assignmentCount,
               COALESCE(SUM(a.status = 'DONE'),0) AS doneCount,
               COALESCE(SUM(CASE WHEN a.status <> 'DONE' THEN a.estimated_minutes ELSE 0 END),0) AS remainingMinutes,
               MIN(CASE WHEN a.status <> 'DONE' THEN a.due_at END) AS nextDue
        FROM enrollment e JOIN course c ON c.id = e.course_id
        LEFT JOIN assignment a ON a.course_id = e.course_id AND a.user_id = e.user_id
        WHERE e.user_id = ? GROUP BY c.id ORDER BY c.code
        """;
    // /courses: browse offerings and enrollment state without exposing other students' identities.
    public static final String CATALOG = """
        SELECT c.*, (e.user_id IS NOT NULL) AS enrolled,
               (SELECT COUNT(*) FROM enrollment all_e WHERE all_e.course_id = c.id) AS enrollmentCount
        FROM course c LEFT JOIN enrollment e ON e.course_id = c.id AND e.user_id = ? ORDER BY c.code
        """;
    // /courses: join a course; duplicate enrollments fail the composite primary key.
    public static final String ENROLL = "INSERT INTO enrollment(user_id,course_id) VALUES (?,?)";
    // /courses: leave a course; dependent assignments/sessions are protected by foreign keys.
    public static final String UNENROLL = "DELETE FROM enrollment WHERE user_id = ? AND course_id = ?";
    // /assignments and /dashboard: search and paginate a student's tasks, joining course context.
    public static final String ASSIGNMENTS = """
        SELECT a.*, c.code AS courseCode, c.title AS courseTitle, c.color AS courseColor
        FROM assignment a JOIN course c ON c.id = a.course_id
        WHERE a.user_id = ? AND (? = '' OR a.status = ?) AND (? = 0 OR a.course_id = ?)
          AND (? = '' OR a.title LIKE ? ESCAPE '!' OR a.notes LIKE ? ESCAPE '!')
        ORDER BY a.due_at, a.id LIMIT ? OFFSET ?
        """;
    // /assignments: count the same filtered result set used by pagination.
    public static final String ASSIGNMENT_COUNT = """
        SELECT COUNT(*) AS total FROM assignment a
        WHERE a.user_id = ? AND (? = '' OR a.status = ?) AND (? = 0 OR a.course_id = ?)
          AND (? = '' OR a.title LIKE ? ESCAPE '!' OR a.notes LIKE ? ESCAPE '!')
        """;
    // /dashboard: bounded, ordered outstanding tasks for the next-actions panel.
    public static final String UPCOMING = """
        SELECT a.*, c.code AS courseCode, c.color AS courseColor FROM assignment a
        JOIN course c ON c.id = a.course_id
        WHERE a.user_id = ? AND a.status <> 'DONE' ORDER BY a.due_at, a.id LIMIT 8
        """;
    // /assignments: insert a personal task for an enrolled course.
    public static final String ADD_ASSIGNMENT = "INSERT INTO assignment(user_id,course_id,title,notes,due_at,priority,status,estimated_minutes) VALUES (?,?,?,?,?,?,?,?)";
    // /assignments: edit all task fields, scoped to the authenticated owner.
    public static final String EDIT_ASSIGNMENT = "UPDATE assignment SET course_id=?,title=?,notes=?,due_at=?,priority=?,status=?,estimated_minutes=? WHERE id=? AND user_id=?";
    // /assignments and /dashboard: mark a task done or reopen it.
    public static final String ASSIGNMENT_STATUS = "UPDATE assignment SET status=? WHERE id=? AND user_id=?";
    // /assignments: delete only the authenticated student's assignment.
    public static final String DELETE_ASSIGNMENT = "DELETE FROM assignment WHERE id=? AND user_id=?";
    // /schedule: indexed week range with course details and predictable ordering.
    public static final String SESSIONS = """
        SELECT s.*, c.code AS courseCode, c.color AS courseColor FROM study_session s
        JOIN course c ON c.id=s.course_id
        WHERE s.user_id=? AND s.starts_at >= ? AND s.starts_at < ? ORDER BY s.starts_at,s.id
        """;
    // /schedule: deadlines for the selected week, including completion state.
    public static final String DEADLINES = """
        SELECT a.id,a.title,a.due_at,a.status,c.code AS courseCode,c.color AS courseColor
        FROM assignment a JOIN course c ON c.id=a.course_id
        WHERE a.user_id=? AND a.due_at >= ? AND a.due_at < ? ORDER BY a.due_at,a.id
        """;
    // /dashboard and /schedule: weekly planned and completed study time.
    public static final String STUDY_TOTALS = """
        SELECT COALESCE(SUM(duration_minutes),0) AS plannedMinutes,
          COALESCE(SUM(CASE WHEN completed THEN duration_minutes ELSE 0 END),0) AS completedMinutes,
          COUNT(*) AS sessionCount FROM study_session WHERE user_id=? AND starts_at >= ? AND starts_at < ?
        """;
    // /schedule: detect overlapping intervals; exclude the session being edited.
    public static final String OVERLAP = """
        SELECT id FROM study_session WHERE user_id=? AND id<>? AND starts_at < ?
          AND TIMESTAMPADD(MINUTE,duration_minutes,starts_at) > ? LIMIT 1
        """;
    // /schedule: create, edit, and delete personal study sessions.
    public static final String ADD_SESSION = "INSERT INTO study_session(user_id,course_id,title,starts_at,duration_minutes,completed,notes) VALUES (?,?,?,?,?,?,?)";
    public static final String EDIT_SESSION = "UPDATE study_session SET course_id=?,title=?,starts_at=?,duration_minutes=?,completed=?,notes=? WHERE id=? AND user_id=?";
    public static final String DELETE_SESSION = "DELETE FROM study_session WHERE id=? AND user_id=?";
    // /dashboard and /schedule: read and upsert one study target for a student's week.
    public static final String GOAL = "SELECT id,week_start AS weekStart,target_minutes AS targetMinutes FROM study_goal WHERE user_id=? AND week_start=?";
    public static final String SAVE_GOAL = "INSERT INTO study_goal(user_id,week_start,target_minutes) VALUES (?,?,?) ON DUPLICATE KEY UPDATE target_minutes=?";
}
