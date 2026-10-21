package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;

/**
 * 本人画面の左上のボタンは「おはよう」と「おやすみ」を時刻で切り替える 1 つのボタン。
 *
 * <p>「おはよう」を押す（今日の起床を記録する）と「おやすみ」に変わる。押していなくても 15 時からは「おやすみ」。
 * 記録できたことは、ペットの言葉と日記の行（10 秒の「とりけす」付き）で分かる。
 * 5 つ目の「おくすり」を入れても 4 枠に収めるためにまとめた（design-principles.md §4）。
 */
public final class WakeSleepButton {

    /** 起床を押していなくても、この時刻からは「おやすみ」になる */
    public static final LocalTime SLEEP_FROM = LocalTime.of(15, 0);

    private WakeSleepButton() {
    }

    /**
     * いま左上のボタンが表す種別。
     *
     * @param wakeRecorded 今日の起床を記録済みか
     */
    public static CareType resolve(LocalTime now, boolean wakeRecorded) {
        return wakeRecorded || !now.isBefore(SLEEP_FROM) ? CareType.SLEEP : CareType.WAKE;
    }
}
