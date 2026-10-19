package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;

/**
 * 本人画面の左上のボタンは「おはよう」と「おやすみ」を時刻で切り替える 1 つのボタン。
 *
 * <p>15 時より前は「おはよう」、15 時からは「おやすみ」。記録の有無では切り替えない
 * （押した直後に文言が変わると、記録できたことが分からなくなるため。白地と時刻で記録済みを示す）。
 * 5 つ目の「おくすり」を入れても 4 枠に収めるためにまとめた（design-principles.md §4）。
 */
public final class WakeSleepButton {

    /** この時刻から「おやすみ」になる */
    public static final LocalTime SLEEP_FROM = LocalTime.of(15, 0);

    private WakeSleepButton() {
    }

    /** いま左上のボタンが表す種別。 */
    public static CareType resolve(LocalTime now) {
        return now.isBefore(SLEEP_FROM) ? CareType.WAKE : CareType.SLEEP;
    }
}
