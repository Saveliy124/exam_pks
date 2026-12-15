package ru.mirea.examcenter.android.util;

import static org.junit.Assert.*;

import org.junit.Test;

import ru.mirea.examcenter.android.model.ExamDtos.*;

import java.util.*;

public class RulesTest {
    @Test
    public void passwordStrengthAndIdentity() {
        String example = "Sample1!Study";
        assertEquals(example, Rules.password(example, "tester@example.org"));
        for (String invalid :
                new String[] {
                    "Aa1!",
                    "no-digits-Here",
                    "UPPERCASE12!",
                    "lowercase12!",
                    "NoSymbols123",
                    "Tester!123abc",
                    "Aa1!" + "я".repeat(35)
                })
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Rules.password(invalid, "tester@example.org"));
    }

    @Test
    public void preparationIsAnIntegerPercentage() {
        assertEquals(0, Rules.percent("0"));
        assertEquals(100, Rules.percent("100"));
        for (String invalid : new String[] {"", "101", "-1", "1.5", "123456789012"})
            assertThrows(IllegalArgumentException.class, () -> Rules.percent(invalid));
    }

    @Test
    public void tagsRespectCsvFormat() {
        assertEquals(Set.of("очно", "зима"), Rules.tags("Очно, зима, очно"));
        assertThrows(IllegalArgumentException.class, () -> Rules.tags("один|два"));
        assertThrows(IllegalArgumentException.class, () -> Rules.tags("1,2,3,4,5,6,7,8,9,10,11"));
    }

    @Test
    public void statusAndMoscowTime() {
        assertEquals("Одобрена", Labels.label("APPROVED"));
        assertEquals("Не оценивается", Labels.label("NOT_APPLICABLE"));
        assertEquals("02.01.2026 · 01:30", Labels.when("2026-01-01T22:30:00Z"));
        assertEquals("02.01.2026 · 01:30", Labels.when("2026-01-02T01:30:00"));
    }

    @Test
    public void transitionsMatchServer() {
        assertArrayEquals(new String[] {"NEW"}, Rules.statuses(null));
        assertArrayEquals(new String[] {"NEW", "APPROVED", "CANCELLED"}, Rules.statuses("NEW"));
        assertArrayEquals(
                new String[] {"APPROVED", "COMPLETED", "CANCELLED"}, Rules.statuses("APPROVED"));
        assertArrayEquals(new String[] {"CANCELLED"}, Rules.statuses("CANCELLED"));
    }

    @Test
    public void previewRequiresValidRowsWithoutErrors() {
        assertFalse(new Preview("id", 1, 1, List.of()).canApply());
        assertFalse(new Preview("id", 0, 0, List.of()).canApply());
        assertTrue(new Preview("id", 2, 0, List.of()).canApply());
    }

    @Test
    public void roleBoundaries() {
        for (String role : new String[] {"VIEWER", "OPERATOR", "ADMIN"}) {
            User u = new User("id", "name", "email", Set.of(role), false, true, 0);
            assertEquals(role.equals("ADMIN"), u.admin());
            assertEquals(!role.equals("VIEWER"), u.editor());
        }
    }
}
