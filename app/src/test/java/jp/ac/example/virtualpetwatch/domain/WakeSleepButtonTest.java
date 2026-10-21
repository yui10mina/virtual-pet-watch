package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WakeSleepButtonTest {

    @Test
    public void wakeUntilRecorded() {
        assertEquals(CareType.WAKE, WakeSleepButton.resolve(false));
    }

    @Test
    public void sleepOnceWakeIsRecorded() {
        // 「おはよう」を押したらその場で「おやすみ」に変わる。時刻では切り替えない（昼寝があるため）
        assertEquals(CareType.SLEEP, WakeSleepButton.resolve(true));
    }
}
