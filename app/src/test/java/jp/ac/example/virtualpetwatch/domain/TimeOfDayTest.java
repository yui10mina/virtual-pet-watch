package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalTime;

public class TimeOfDayTest {

    @Test
    public void boundaries() {
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.from(LocalTime.of(4, 59)));
        assertEquals(TimeOfDay.MORNING, TimeOfDay.from(LocalTime.of(5, 0)));
        assertEquals(TimeOfDay.MORNING, TimeOfDay.from(LocalTime.of(9, 59)));
        assertEquals(TimeOfDay.DAY, TimeOfDay.from(LocalTime.of(10, 0)));
        assertEquals(TimeOfDay.DAY, TimeOfDay.from(LocalTime.of(16, 59)));
        assertEquals(TimeOfDay.EVENING, TimeOfDay.from(LocalTime.of(17, 0)));
        assertEquals(TimeOfDay.EVENING, TimeOfDay.from(LocalTime.of(20, 59)));
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.from(LocalTime.of(21, 0)));
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.from(LocalTime.MIDNIGHT));
    }
}
