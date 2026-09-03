package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;

/** 画面の背景を切り替えるための時間帯。 */
public enum TimeOfDay {
    /** 5:00〜9:59 */
    MORNING,
    /** 10:00〜16:59 */
    DAY,
    /** 17:00〜20:59 */
    EVENING,
    /** 21:00〜4:59 */
    NIGHT;

    public static TimeOfDay from(LocalTime time) {
        int hour = time.getHour();
        if (hour >= 21 || hour < 5) {
            return NIGHT;
        }
        if (hour < 10) {
            return MORNING;
        }
        if (hour < 17) {
            return DAY;
        }
        return EVENING;
    }
}
