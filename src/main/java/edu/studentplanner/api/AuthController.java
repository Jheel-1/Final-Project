package edu.studentplanner.api;

import edu.studentplanner.data.Database;
import edu.studentplanner.data.Sql;
import edu.studentplanner.security.LoginLimiter;
import edu.studentplanner.security.Passwords;
import edu.studentplanner.security.SessionSecurity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record User(long id, String username, String email, String displayName) {}
    public record Login(String username, String password) {
        @Override public String toString() { return "Login[credentials redacted]"; }
    }
    public record Signup(String username, String email, String displayName, String password) {
        @Override public String toString() { return "Signup[credentials redacted]"; }
    }
    private final Database db;
    private final LoginLimiter limiter;
    private final String dummyHash = Passwords.hash("unused-timing-padding");
    public AuthController(Database db, LoginLimiter limiter) { this.db = db; this.limiter = limiter; }

    @GetMapping("/session")
    public Map<String, Object> session(HttpServletRequest request) {
        HttpSession session = request.getSession();
        Object user = session.getAttribute("user");
        return Map.of("authenticated", user != null, "user", user == null ? Map.of() : user, "csrfToken", SessionSecurity.csrf(session));
    }
    @PostMapping("/signup")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> signup(@RequestBody Signup body, HttpServletRequest request) {
        limiter.check(request.getRemoteAddr());
        String username = username(body.username());
        String email = Validation.text(body.email(), "Email", 254).toLowerCase(Locale.ROOT);
        if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new ApiException(400, "Enter a valid email address.");
        String name = Validation.text(body.displayName(), "Display name", 80);
        if (body.password() == null || body.password().length() < 12 || body.password().length() > 128 || body.password().isBlank())
            throw new ApiException(400, "Use a password between 12 and 128 characters.");
        try {
            long id = db.insert(Sql.SIGNUP, username, email, name, Passwords.hash(body.password()));
            establish(request, new User(id, username, email, name));
            return session(request);
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "That username or email is already registered.");
        }
    }
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Login body, HttpServletRequest request) {
        limiter.check(request.getRemoteAddr());
        String username = Validation.text(body.username(), "Username", 40).toLowerCase(Locale.ROOT);
        Map<String, Object> row = db.one(Sql.LOGIN, username);
        boolean valid = Passwords.verify(body.password(), row.isEmpty() ? dummyHash : (String) row.get("password_hash"));
        if (row.isEmpty() || !valid) throw new ApiException(401, "The username or password is incorrect.");
        establish(request, new User(((Number) row.get("id")).longValue(), (String) row.get("username"), (String) row.get("email"), (String) row.get("displayName")));
        return session(request);
    }
    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        request.getSession().invalidate();
        return session(request);
    }
    private String username(String value) {
        String username = Validation.text(value, "Username", 40).toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9_]{3,40}")) throw new ApiException(400, "Use 3–40 letters, numbers, or underscores for your username.");
        return username;
    }
    private void establish(HttpServletRequest request, User user) {
        HttpSession session = request.getSession();
        request.changeSessionId();
        session.setAttribute("user", user);
        session.removeAttribute("csrf");
        SessionSecurity.csrf(session);
    }
}
