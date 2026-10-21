package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

public class WakeSleepButtonTest {

    @Test
    public void alternatesWithTheLastRecord() {
        assertEquals("まだ何も押していない朝は「おはよう」", CareType.WAKE, WakeSleepButton.resolve(null));
        assertEquals("おはようの次は おやすみ", CareType.SLEEP, WakeSleepButton.resolve(CareType.WAKE));
        assertEquals("おやすみ（昼寝）の次は おはよう", CareType.WAKE, WakeSleepButton.resolve(CareType.SLEEP));
    }

    @Test
    public void nextSlotFollowsTodayCount() {
        assertEquals("wake", WakeSleepButton.nextSlotKey(CareType.WAKE, Collections.emptySet()));
        assertEquals("wake_1", WakeSleepButton.nextSlotKey(CareType.WAKE, new HashSet<>(Arrays.asList("wake", "sleep", "meal"))));
        assertEquals("sleep_2", WakeSleepButton.nextSlotKey(CareType.SLEEP, new HashSet<>(Arrays.asList("sleep", "sleep_1"))));
    }

    @Test
    public void reusesTheLastSlotBeyondTheLimit() {
        assertEquals("wake_4", WakeSleepButton.nextSlotKey(CareType.WAKE,
                new HashSet<>(Arrays.asList("wake", "wake_1", "wake_2", "wake_3"))));
        assertEquals("wake_4", WakeSleepButton.nextSlotKey(CareType.WAKE,
                new HashSet<>(Arrays.asList("wake", "wake_1", "wake_2", "wake_3", "wake_4"))));
    }
}
