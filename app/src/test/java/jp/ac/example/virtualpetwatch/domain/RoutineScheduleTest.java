package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public class RoutineScheduleTest {

    private final RoutineSchedule wake = new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 30), 90, true, true);

    @Test
    public void deadlineAddsGrace() {
        assertEquals(LocalTime.of(9, 0), wake.deadline());
    }

    @Test
    public void overdueOnlyAfterDeadline() {
        assertFalse(wake.isOverdue(LocalTime.of(8, 59)));
        assertFalse("期限ちょうどはまだ未確認にしない", wake.isOverdue(LocalTime.of(9, 0)));
        assertTrue(wake.isOverdue(LocalTime.of(9, 1)));
    }

    @Test
    public void disabledRoutineIsNeverOverdue() {
        RoutineSchedule disabled = new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 30), 90, false, true);
        assertFalse(disabled.isOverdue(LocalTime.of(23, 0)));
    }

    @Test
    public void nextPromptIsTodayIfStillAhead() {
        LocalDateTime now = LocalDateTime.of(2026, 9, 2, 6, 0);
        assertEquals(LocalDateTime.of(2026, 9, 2, 7, 30), wake.nextPromptAt(now));
    }

    @Test
    public void nextPromptIsTomorrowIfPassed() {
        LocalDateTime now = LocalDateTime.of(2026, 9, 2, 7, 30);
        assertEquals(LocalDateTime.of(2026, 9, 3, 7, 30), wake.nextPromptAt(now));
    }

    @Test
    public void deadlineOnDate() {
        assertEquals(LocalDateTime.of(2026, 9, 2, 9, 0), wake.deadlineOn(LocalDate.of(2026, 9, 2)));
    }

    @Test
    public void timeTextRoundTrips() {
        assertEquals("07:30", wake.expectedTimeText());
        assertEquals(LocalTime.of(7, 30), RoutineSchedule.parseTime("07:30"));
        assertEquals(LocalTime.of(7, 30), RoutineSchedule.parseTime(" 07:30 "));
    }

    @Test
    public void parseTimeRejectsGarbage() {
        assertNull(RoutineSchedule.parseTime("7:30"));
        assertNull(RoutineSchedule.parseTime("25:00"));
        assertNull(RoutineSchedule.parseTime("abc"));
        assertNull(RoutineSchedule.parseTime(null));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsGraceAboveMax() {
        new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 30), 241, true, true);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNegativeGrace() {
        new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 30), -1, true, true);
    }

    @Test
    public void slotKeyFollowsIndex() {
        assertEquals("wake", wake.slotKey());
        RoutineSchedule lunch = new RoutineSchedule(CareType.MEAL, 1, LocalTime.of(12, 0), 60, true, true);
        assertEquals("meal_1", lunch.slotKey());
        assertEquals(1, lunch.getIndex());
        assertEquals("meal_2", lunch.withIndex(2).slotKey());
        assertEquals(LocalTime.of(12, 0), lunch.withIndex(2).getExpectedTime());
    }

    @Test
    public void defaultsExistForEveryType() {
        for (CareType type : CareType.values()) {
            RoutineSchedule schedule = RoutineSchedule.defaultFor(type);
            assertEquals(type, schedule.getType());
        }
        assertFalse("おやすみは未確認判定の対象にしない", RoutineSchedule.defaultFor(CareType.SLEEP).isEnabled());
        assertFalse("おくすりは家族が使うと決めるまで判定しない", RoutineSchedule.defaultFor(CareType.MEDICINE).isEnabled());
        assertFalse(RoutineSchedule.defaultFor(CareType.MEDICINE).isPromptEnabled());
    }
}
