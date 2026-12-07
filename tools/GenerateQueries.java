import edu.studentplanner.data.Sql;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Exports the exact compiled SQL constants; fails if any statement lacks documentation. */
public class GenerateQueries {
    record Info(String pages, String endpoints, String purpose, String parameters) {}
    public static void main(String[] args) throws Exception {
        Map<String, Info> entries = new LinkedHashMap<>();
        entries.put("LOGIN", new Info("/login", "POST /api/auth/login", "Look up a student by canonical username; compare the stored hash on the server.", "1: lower-case username"));
        entries.put("SIGNUP", new Info("/signup", "POST /api/auth/signup", "Register a student with a salted password hash; database uniqueness prevents duplicate usernames/emails.", "1: username; 2: email; 3: display name; 4: encoded PBKDF2 hash (never plaintext)"));
        entries.put("LOCK_USER", new Info("/schedule", "POST /api/sessions; PUT/DELETE /api/sessions/{id}", "Lock the authenticated student's row inside a transaction so concurrent schedule changes serialize.", "1: authenticated user ID; lock held until transaction completion"));
        entries.put("STATS", new Info("/dashboard", "GET /api/dashboard", "Aggregate total/completed/open/overdue/upcoming assignments and remaining estimated work for one student.", "1: current planner-local time; 2: same current time; 3: current time + 7 days; 4: authenticated user ID"));
        entries.put("MY_COURSES", new Info("/dashboard; /courses; course selectors on /assignments and /schedule", "GET /api/dashboard; GET /api/courses", "Join enrollment and courses to personal assignments; aggregate completion, remaining work, and the next deadline while retaining empty courses.", "1: authenticated user ID"));
        entries.put("CATALOG", new Info("/courses", "GET /api/courses", "List course offerings, the current student's enrollment state, and aggregate enrollment counts without exposing student identities.", "1: authenticated user ID"));
        entries.put("ENROLL", new Info("/courses", "POST /api/courses/{id}/enrollment", "Enroll the current student in a catalog course; the composite PK prevents duplicates.", "1: authenticated user ID; 2: selected course ID"));
        entries.put("UNENROLL", new Info("/courses", "DELETE /api/courses/{id}/enrollment", "Leave an enrolled course; FK constraints reject removal while assignments or sessions still reference the enrollment.", "1: authenticated user ID; 2: selected course ID"));
        entries.put("ASSIGNMENTS", new Info("/assignments", "GET /api/assignments", "Retrieve joined assignment/course details using status/course/text filters and stable 12-row pagination.", "1: user ID; 2-3: status or empty string; 4-5: course ID or 0; 6: raw search text or empty string; 7-8: escaped LIKE pattern; 9: page size 12; 10: (page - 1) * 12"));
        entries.put("ASSIGNMENT_COUNT", new Info("/assignments", "GET /api/assignments", "Count the same filtered assignment set to display pagination totals.", "1-8: same filter bindings as ASSIGNMENTS"));
        entries.put("UPCOMING", new Info("/dashboard", "GET /api/dashboard; GET /api/assistant/focus; POST /api/assistant/ask", "Join the earliest eight unfinished personal assignments with course labels for next actions and read-only planning assistance.", "1: authenticated user ID"));
        entries.put("ADD_ASSIGNMENT", new Info("/assignments; /dashboard", "POST /api/assignments", "Create a personal assignment for an enrolled course and return its generated ID.", "1: user ID; 2: course ID; 3: title; 4: notes; 5: due datetime; 6: priority; 7: status; 8: estimated minutes"));
        entries.put("EDIT_ASSIGNMENT", new Info("/assignments", "PUT /api/assignments/{id}", "Edit assignment fields only when the assignment belongs to the authenticated student.", "1: course ID; 2: title; 3: notes; 4: due datetime; 5: priority; 6: status; 7: estimated minutes; 8: assignment ID; 9: user ID"));
        entries.put("ASSIGNMENT_STATUS", new Info("/assignments; /dashboard", "PATCH /api/assignments/{id}/status", "Complete, reopen, or otherwise update the status of an owned assignment.", "1: TODO, IN_PROGRESS, or DONE; 2: assignment ID; 3: user ID"));
        entries.put("DELETE_ASSIGNMENT", new Info("/assignments", "DELETE /api/assignments/{id}", "Delete an assignment owned by the authenticated student.", "1: assignment ID; 2: user ID"));
        entries.put("SESSIONS", new Info("/schedule", "GET /api/schedule", "Join a student's sessions to their courses for the selected week, ordered by start time and ID.", "1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive"));
        entries.put("DEADLINES", new Info("/schedule", "GET /api/schedule", "Join a student's assignment deadlines with course display information for the selected week.", "1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive"));
        entries.put("STUDY_TOTALS", new Info("/dashboard; /schedule", "GET /api/dashboard; GET /api/schedule", "Aggregate planned minutes, completed minutes, and session count for one student's week.", "1: user ID; 2: Monday 00:00 inclusive; 3: following Monday 00:00 exclusive"));
        entries.put("OVERLAP", new Info("/schedule", "POST /api/sessions; PUT /api/sessions/{id}", "Find any overlapping session after LOCK_USER; strict interval comparisons allow adjacent sessions.", "1: user ID; 2: edited session ID, or 0 when creating; 3: proposed end datetime; 4: proposed start datetime"));
        entries.put("ADD_SESSION", new Info("/schedule", "POST /api/sessions", "Create a study session for an enrolled course within the schedule transaction.", "1: user ID; 2: course ID; 3: title; 4: start datetime; 5: duration minutes; 6: completed boolean; 7: notes"));
        entries.put("EDIT_SESSION", new Info("/schedule", "PUT /api/sessions/{id}", "Edit or mark completed an owned session after overlap validation in the same transaction.", "1: course ID; 2: title; 3: start datetime; 4: duration minutes; 5: completed boolean; 6: notes; 7: session ID; 8: user ID"));
        entries.put("DELETE_SESSION", new Info("/schedule", "DELETE /api/sessions/{id}", "Delete an owned study session while holding the student's scheduling lock.", "1: session ID; 2: user ID"));
        entries.put("GOAL", new Info("/dashboard; /schedule", "GET /api/dashboard; GET /api/schedule; PUT /api/goal", "Read the current student's goal for a normalized Monday week; absent goals are represented as unset in the UI.", "1: user ID; 2: Monday week-start date"));
        entries.put("SAVE_GOAL", new Info("/dashboard; /schedule", "PUT /api/goal", "Insert or update a weekly target using the unique (user_id, week_start) key.", "1: user ID; 2: Monday week-start date; 3-4: same target minutes"));
        for (Field field : Sql.class.getFields()) if (field.getType() == String.class && !entries.containsKey(field.getName())) throw new IllegalStateException("Undocumented SQL: " + field.getName());
        StringBuilder out = new StringBuilder("-- STUDYSPACE: COMPLETE APPLICATION SQL CATALOG\n-- Generated from src/main/java/edu/studentplanner/data/Sql.java by tools/GenerateQueries.java.\n-- All 24 independent runtime statements are documented, including transaction-lock SQL.\n-- Question marks are JDBC PreparedStatement placeholders, not executable SQL literals.\n-- This is a reference catalog, NOT a batch migration to run against the database.\n-- user ID always comes from the authenticated server session, never a submitted owner ID.\n-- Search escapes ! as !!, % as !%, and _ as !_ before surrounding the text with %.\n-- Aggregate/join examples: STATS, MY_COURSES, CATALOG, ASSIGNMENTS, UPCOMING,\n-- SESSIONS, DEADLINES, STUDY_TOTALS. DDL/seed/benchmark SQL is documented separately.\n\n");
        int number = 0;
        for (var entry : entries.entrySet()) {
            Info info = entry.getValue();
            String sql = (String) Sql.class.getField(entry.getKey()).get(null);
            out.append("-- Q").append(String.format("%02d", ++number)).append(" / ").append(entry.getKey()).append('\n')
                .append("-- Purpose: ").append(info.purpose()).append('\n')
                .append("-- Page URL: ").append(info.pages()).append('\n')
                .append("-- API: ").append(info.endpoints()).append('\n')
                .append("-- Bindings: ").append(info.parameters()).append('\n')
                .append(sql.strip()).append(";\n\n");
        }
        Files.writeString(Path.of("queries.sql"), out.toString().stripTrailing() + "\n", StandardCharsets.UTF_8);
        System.out.println("Exported " + number + " exact application statements to queries.sql");
    }
}
