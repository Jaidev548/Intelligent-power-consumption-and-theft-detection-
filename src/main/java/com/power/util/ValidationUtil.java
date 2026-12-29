package com.power.util;

import java.util.regex.Pattern;

/**
 * Server-side input validation and sanitization helpers.
 */
public class ValidationUtil {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern CODE_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{3,30}$");

    public static String sanitize(String input) {
        if (input == null) {
            return "";
        }
        return input.trim()
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    public static String cleanRaw(String input) {
        return input == null ? "" : input.trim();
    }

    public static boolean isBlank(String input) {
        return input == null || input.trim().isEmpty();
    }

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static boolean isValidCode(String code) {
        return code != null && CODE_PATTERN.matcher(code.trim()).matches();
    }

    public static double parseDouble(String raw, double fallback) {
        if (isBlank(raw)) return fallback;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static int parseInt(String raw, int fallback) {
        if (isBlank(raw)) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
