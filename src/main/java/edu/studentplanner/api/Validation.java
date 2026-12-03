package edu.studentplanner.api;

import java.time.LocalDateTime;
import java.util.Set;

public final class Validation {
    private Validation() {}
    public static String text(String value, String label, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max)
            throw new ApiException(400, label + " is required and must be at most " + max + " characters.");
        return value.strip();
    }
    public static String notes(String value) {
        if (value == null) return "";
        if (value.length() > 2000) throw new ApiException(400, "Notes must be at most 2,000 characters.");
        return value.strip();
    }
    public static String choice(String value, String label, String... choices) {
        if (value == null || !Set.of(choices).contains(value)) throw new ApiException(400, "Choose a valid " + label + ".");
        return value;
    }
    public static int number(Integer value, String label, int min, int max) {
        if (value == null || value < min || value > max)
            throw new ApiException(400, label + " must be between " + min + " and " + max + ".");
        return value;
    }
    public static long id(Long value) {
        if (value == null || value < 1) throw new ApiException(400, "Choose a course.");
        return value;
    }
    public static LocalDateTime dateTime(LocalDateTime value) {
        if (value == null || value.getYear() < 2000 || value.getYear() > 2100)
            throw new ApiException(400, "Choose a date between 2000 and 2100.");
        return value.withSecond(0).withNano(0);
    }
}
