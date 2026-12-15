package ru.mirea.examcenter.android.util;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class Labels {
    private Labels() {}

    public static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm");

    public static String when(String raw) {
        if (raw == null) return "—";
        try {
            return raw.endsWith("Z") || raw.contains("+")
                    ? Instant.parse(raw).atZone(MOSCOW).format(DATE)
                    : LocalDateTime.parse(raw).format(DATE);
        } catch (DateTimeException ex) {
            return raw;
        }
    }

    public static String roles(Set<String> values) {
        List<String> names = new ArrayList<>();
        for (String value : values) names.add(label(value));
        return String.join(", ", names);
    }

    public static String label(String value) {
        return switch (value) {
            case "NEW" -> "Новая";
            case "APPROVED" -> "Одобрена";
            case "COMPLETED" -> "Завершена";
            case "CANCELLED" -> "Отменена";
            case "LOW" -> "Низкий";
            case "MEDIUM" -> "Средний";
            case "HIGH" -> "Высокий";
            case "CRITICAL" -> "Критический";
            case "NOT_APPLICABLE" -> "Не оценивается";
            case "ADMIN" -> "Администратор";
            case "OPERATOR" -> "Оператор";
            case "VIEWER" -> "Наблюдатель";
            case "ACTIVE" -> "Активные";
            case "ARCHIVED" -> "В архиве";
            case "ALL" -> "Все заявки";
            case "true" -> "Проверены";
            case "false" -> "Не проверены";
            case "LT" -> "Меньше";
            case "LTE" -> "Не больше";
            case "EQ" -> "Равно";
            case "GTE" -> "Не меньше";
            case "GT" -> "Больше";
            case "" -> "Любые";
            default -> value;
        };
    }
}
