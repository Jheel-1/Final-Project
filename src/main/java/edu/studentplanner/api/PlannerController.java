package edu.studentplanner.api;

import edu.studentplanner.api.AuthController.User;
import edu.studentplanner.data.Database;
import edu.studentplanner.data.Sql;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PlannerController {
    public record Assignment(Long courseId, String title, String notes, LocalDateTime dueAt, String priority, String status, Integer estimatedMinutes) {}
    public record Status(String status) {}
    public record Session(Long courseId, String title, LocalDateTime startsAt, Integer durationMinutes, Boolean completed, String notes) {}
    public record Goal(LocalDate weekStart, Integer targetMinutes) {}
    private final Database db;
    private final ZoneId zone;
    public PlannerController(Database db, @Value("${planner.time-zone}") String zone) { this.db = db; this.zone = ZoneId.of(zone); }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@SessionAttribute("user") User user) {
        LocalDateTime now = LocalDateTime.now(zone);
        LocalDate week = week(now.toLocalDate());
        return Map.of("stats", db.one(Sql.STATS, now, now, now.plusDays(7), user.id()),
                "courses", db.rows(Sql.MY_COURSES, user.id()), "upcoming", db.rows(Sql.UPCOMING, user.id()),
                "study", db.one(Sql.STUDY_TOTALS, user.id(), week.atStartOfDay(), week.plusWeeks(1).atStartOfDay()),
                "goal", goal(user.id(), week), "weekStart", week, "today", now.toLocalDate(), "timeZone", zone.toString());
    }
    @GetMapping("/courses")
    public Map<String, Object> courses(@SessionAttribute("user") User user) {
        return Map.of("enrolled", db.rows(Sql.MY_COURSES, user.id()), "catalog", db.rows(Sql.CATALOG, user.id()));
    }
    @PostMapping("/courses/{id}/enrollment")
    public Map<String, Object> enroll(@SessionAttribute("user") User user, @PathVariable long id) {
        try { db.update(Sql.ENROLL, user.id(), id); }
        catch (DuplicateKeyException e) { throw new ApiException(409, "You are already enrolled in this course."); }
        return Map.of("saved", true);
    }
    @DeleteMapping("/courses/{id}/enrollment")
    public Map<String, Object> unenroll(@SessionAttribute("user") User user, @PathVariable long id) {
        try { requireChanged(db.update(Sql.UNENROLL, user.id(), id)); }
        catch (DataIntegrityViolationException e) { throw new ApiException(409, "Remove this course's assignments and study sessions before leaving it."); }
        return Map.of("deleted", true);
    }
    @GetMapping("/assignments")
    public Map<String, Object> assignments(@SessionAttribute("user") User user,
            @RequestParam(defaultValue="") String status, @RequestParam(defaultValue="0") long courseId,
            @RequestParam(defaultValue="") String q, @RequestParam(defaultValue="1") int page) {
        if (!status.isEmpty()) Validation.choice(status, "status", "TODO", "IN_PROGRESS", "DONE");
        if (q.length() > 100 || page < 1 || page > 100_000 || courseId < 0) throw new ApiException(400, "Invalid search or page.");
        String search = "%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return Map.of("items", db.rows(Sql.ASSIGNMENTS, user.id(), status, status, courseId, courseId, q, search, search, 12, (page - 1) * 12),
                "total", db.one(Sql.ASSIGNMENT_COUNT, user.id(), status, status, courseId, courseId, q, search, search).get("total"),
                "page", page, "pageSize", 12);
    }
    @PostMapping("/assignments")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> addAssignment(@SessionAttribute("user") User user, @RequestBody Assignment body) {
        Assignment task = validate(body);
        long id = db.insert(Sql.ADD_ASSIGNMENT, user.id(), task.courseId(), task.title(), task.notes(), task.dueAt(), task.priority(), task.status(), task.estimatedMinutes());
        return Map.of("id", id);
    }
    @PutMapping("/assignments/{id}")
    public Map<String, Object> editAssignment(@SessionAttribute("user") User user, @PathVariable long id, @RequestBody Assignment body) {
        Assignment task = validate(body);
        requireChanged(db.update(Sql.EDIT_ASSIGNMENT, task.courseId(), task.title(), task.notes(), task.dueAt(), task.priority(), task.status(), task.estimatedMinutes(), id, user.id()));
        return Map.of("saved", true);
    }
    @PatchMapping("/assignments/{id}/status")
    public Map<String, Object> status(@SessionAttribute("user") User user, @PathVariable long id, @RequestBody Status body) {
        requireChanged(db.update(Sql.ASSIGNMENT_STATUS, Validation.choice(body.status(), "status", "TODO", "IN_PROGRESS", "DONE"), id, user.id()));
        return Map.of("saved", true);
    }
    @DeleteMapping("/assignments/{id}")
    public Map<String, Object> deleteAssignment(@SessionAttribute("user") User user, @PathVariable long id) {
        requireChanged(db.update(Sql.DELETE_ASSIGNMENT, id, user.id()));
        return Map.of("deleted", true);
    }
    @GetMapping("/schedule")
    public Map<String, Object> schedule(@SessionAttribute("user") User user, @RequestParam(required=false) LocalDate start) {
        LocalDate week = week(start == null ? LocalDate.now(zone) : start);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("weekStart", week);
        result.put("timeZone", zone.toString());
        result.put("sessions", db.rows(Sql.SESSIONS, user.id(), week.atStartOfDay(), week.plusWeeks(1).atStartOfDay()));
        result.put("deadlines", db.rows(Sql.DEADLINES, user.id(), week.atStartOfDay(), week.plusWeeks(1).atStartOfDay()));
        result.put("study", db.one(Sql.STUDY_TOTALS, user.id(), week.atStartOfDay(), week.plusWeeks(1).atStartOfDay()));
        result.put("goal", goal(user.id(), week));
        return result;
    }
    @PostMapping("/sessions")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> addSession(@SessionAttribute("user") User user, @RequestBody Session body) {
        Session session = validate(body);
        checkOverlap(user.id(), 0, session);
        return Map.of("id", db.insert(Sql.ADD_SESSION, user.id(), session.courseId(), session.title(), session.startsAt(), session.durationMinutes(), session.completed(), session.notes()));
    }
    @PutMapping("/sessions/{id}")
    @Transactional
    public Map<String, Object> editSession(@SessionAttribute("user") User user, @PathVariable long id, @RequestBody Session body) {
        Session session = validate(body);
        checkOverlap(user.id(), id, session);
        requireChanged(db.update(Sql.EDIT_SESSION, session.courseId(), session.title(), session.startsAt(), session.durationMinutes(), session.completed(), session.notes(), id, user.id()));
        return Map.of("saved", true);
    }
    @DeleteMapping("/sessions/{id}")
    @Transactional
    public Map<String, Object> deleteSession(@SessionAttribute("user") User user, @PathVariable long id) {
        db.one(Sql.LOCK_USER, user.id());
        requireChanged(db.update(Sql.DELETE_SESSION, id, user.id()));
        return Map.of("deleted", true);
    }
    @PutMapping("/goal")
    public Map<String, Object> saveGoal(@SessionAttribute("user") User user, @RequestBody Goal body) {
        if (body.weekStart() == null) throw new ApiException(400, "Choose a week.");
        int target = Validation.number(body.targetMinutes(), "Weekly goal in minutes", 30, 6000);
        LocalDate week = week(body.weekStart());
        db.update(Sql.SAVE_GOAL, user.id(), week, target, target);
        return goal(user.id(), week);
    }
    private Map<String, Object> goal(long user, LocalDate week) {
        Map<String, Object> goal = db.one(Sql.GOAL, user, week);
        return goal.isEmpty() ? Map.of("weekStart", week, "targetMinutes", 0) : goal;
    }
    private LocalDate week(LocalDate date) {
        if (date.getYear() < 2000 || date.getYear() > 2100) throw new ApiException(400, "Choose a date between 2000 and 2100.");
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
    private Assignment validate(Assignment task) {
        return new Assignment(Validation.id(task.courseId()), Validation.text(task.title(), "Title", 160), Validation.notes(task.notes()),
                Validation.dateTime(task.dueAt()), Validation.choice(task.priority(), "priority", "LOW", "MEDIUM", "HIGH"),
                Validation.choice(task.status(), "status", "TODO", "IN_PROGRESS", "DONE"), Validation.number(task.estimatedMinutes(), "Estimated minutes", 5, 2400));
    }
    private Session validate(Session session) {
        return new Session(Validation.id(session.courseId()), Validation.text(session.title(), "Title", 160), Validation.dateTime(session.startsAt()),
                Validation.number(session.durationMinutes(), "Session length", 15, 480), Boolean.TRUE.equals(session.completed()), Validation.notes(session.notes()));
    }
    private void checkOverlap(long user, long id, Session session) {
        db.one(Sql.LOCK_USER, user);
        if (!db.rows(Sql.OVERLAP, user, id, session.startsAt().plusMinutes(session.durationMinutes()), session.startsAt()).isEmpty())
            throw new ApiException(409, "That time overlaps another study session. Choose a different time.");
    }
    private void requireChanged(int count) {
        if (count == 0) throw new ApiException(404, "This item was not found in your planner.");
    }
}
