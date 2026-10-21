package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalTime;

public class WakeSleepButtonTest {

    @Test
    public void wakeUntilRecordedBeforeThreeInTheAfternoon() {
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(0, 0), false));
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(7, 30), false));
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(LocalTime.of(14, 59), false));
    }

    @Test
    public void sleepOnceWakeIsRecorded() {
        // 「おはよう」を押したらその場で「おやすみ」に変わる
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(7, 31), true));
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(0, 30), true));
    }

    @Test
    public void sleepFromThreeInTheAfternoonEvenWithoutWake() {
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(15, 0), false));
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(21, 30), false));
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(LocalTime.of(23, 59), false));
    }
}
