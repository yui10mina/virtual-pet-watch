package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalTime;

public class WakeSleepButtonTest {

    @Test
    public void wakeBeforeThreeInTheAfternoon() {
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(0, 0)));
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(7, 30)));
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(14, 59)));
    }

    @Test
    public void sleepFromThreeInTheAfternoon() {
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(15, 0)));
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(21, 30)));
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(23, 59)));
    }
}
