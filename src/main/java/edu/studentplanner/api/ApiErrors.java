package edu.studentplanner.api;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);
    @ExceptionHandler(ApiException.class)
    ResponseEntity<?> invalid(ApiException e) { return ResponseEntity.status(e.status()).body(Map.of("error", e.getMessage())); }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> malformed(Exception e) { return ResponseEntity.badRequest().body(Map.of("error", "Check the fields and enter valid values.")); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<?> constraint(DataIntegrityViolationException e) {
        return ResponseEntity.status(409).body(Map.of("error", "This change conflicts with existing data. Check your enrollment and try again."));
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> database(DataAccessException e) {
        // Do not log parameters: they can contain passwords or personal planner notes.
        LOG.error("Database operation failed ({})", e.getClass().getSimpleName());
        return ResponseEntity.status(503).body(Map.of("error", "The database is unavailable. Please try again shortly."));
    }
}
