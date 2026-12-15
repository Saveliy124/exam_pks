package ru.mirea.examcenter.android.util;

import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Rules {
    private Rules() {}

    public static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    public static String password(String value, String email) {
        require(
                value.length() >= 12 && value.getBytes(StandardCharsets.UTF_8).length <= 72,
                "Нужно от 12 символов и не более 72 байт UTF-8");
        require(
                value.chars().anyMatch(Character::isUpperCase)
                        && value.chars().anyMatch(Character::isLowerCase)
                        && value.chars().anyMatch(Character::isDigit)
                        && !value.chars().allMatch(Character::isLetterOrDigit),
                "Нужны заглавная и строчная буквы, цифра и специальный символ");
        String local = email.toLowerCase(Locale.ROOT).split("@", 2)[0];
        require(
                local.length() < 4 || !value.toLowerCase(Locale.ROOT).contains(local),
                "Уберите имя учётной записи из пароля");
        return value;
    }

    public static int percent(String value) {
        require(
                value.matches("[0-9]{1,3}") && Integer.parseInt(value) <= 100,
                "Укажите целое число от 0 до 100");
        return Integer.parseInt(value);
    }

    public static String tag(String name) {
        String tag = name.trim().toLowerCase(Locale.ROOT);
        require(
                !tag.isEmpty()
                        && tag.length() <= 50
                        && !tag.contains("|")
                        && !tag.contains(",")
                        && tag.chars().noneMatch(Character::isISOControl),
                "Тег должен содержать 1–50 символов без запятых и |");
        return tag;
    }

    public static Set<String> tags(String raw) {
        Set<String> values = new LinkedHashSet<>();
        if (!raw.trim().isEmpty()) for (String part : raw.split(",", -1)) values.add(tag(part));
        require(values.size() <= 10, "Допускается до 10 тегов");
        return values;
    }

    public static String[] statuses(String current) {
        if (current == null) return new String[] {"NEW"};
        return switch (current) {
            case "NEW" -> new String[] {"NEW", "APPROVED", "CANCELLED"};
            case "APPROVED" -> new String[] {"APPROVED", "COMPLETED", "CANCELLED"};
            default -> new String[] {current};
        };
    }
}
