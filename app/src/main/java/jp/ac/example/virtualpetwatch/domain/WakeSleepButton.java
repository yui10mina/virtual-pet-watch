package jp.ac.example.virtualpetwatch.domain;

import java.util.Set;

/**
 * 本人画面の左上のボタンは「おはよう」と「おやすみ」を交互に出す 1 つのボタン。
 *
 * <p>最後に押したのが「おはよう」なら次は「おやすみ」、「おやすみ」なら次は「おはよう」。
 * 時刻では切り替えない（班の決定 2026-10-21: おはようは起床の合図なので、昼寝の寝起きも記録したい）。
 * 1 日に起床・就寝を 4 回ずつまで持てる（{@link SlotKey#MAX_SLOTS}。枠は "wake", "wake_1" … の順に使う）。
 * 5 つ目の「おくすり」を入れても 4 枠に収めるためにまとめた（design-principles.md §4）。
 *
 * <p>家族の生活リズム設定にある起床・おやすみの枠は 1 つ（朝の起床と夜の就寝）。昼寝の記録は 2 つ目以降の
 * 枠に入り、家族のタイムラインには「おやすみしたよ 13:00」「起きたよ 14:30」の事実として並ぶ。
 */
public final class WakeSleepButton {

    private WakeSleepButton() {
    }

    /**
     * いま左上のボタンが表す種別。
     *
     * @param latest 今日最後に記録した起床／就寝の種別（無ければ null）
     */
    public static CareType resolve(CareType latest) {
        return latest == CareType.WAKE ? CareType.SLEEP : CareType.WAKE;
    }

    /**
     * 次に記録する枠の識別子。その種別の今日の記録数を添字にする（上限に達したら最後の枠を更新する）。
     *
     * @param recordedSlotKeys 今日記録した枠の識別子
     */
    public static String nextSlotKey(CareType type, Set<String> recordedSlotKeys) {
        int count = 0;
        for (String key : recordedSlotKeys) {
            SlotKey parsed = SlotKey.parse(key);
            if (parsed != null && parsed.getType() == type) {
                count++;
            }
        }
        return SlotKey.of(type, Math.min(count, SlotKey.MAX_SLOTS - 1));
    }
}
