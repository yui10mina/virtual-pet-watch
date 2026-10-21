package jp.ac.example.virtualpetwatch.domain;

/**
 * 本人画面の左上のボタンは「おはよう」と「おやすみ」を兼ねる 1 つのボタン。
 *
 * <p>その日の「おはよう」を押す（起床を記録する）まではずっと「おはよう」、押したあとは「おやすみ」。
 * 時刻では切り替えない（昼寝をする人がいるため。班の決定 2026-10-21）。
 * 記録できたことは、ペットの言葉と日記の行（10 秒の「とりけす」付き）で分かる。
 * 5 つ目の「おくすり」を入れても 4 枠に収めるためにまとめた（design-principles.md §4）。
 *
 * <p>制約: その日に「おはよう」を押していないと「おやすみ」は記録できない。
 * 日付は 0 時で変わるので、0 時を過ぎてからの「おやすみ」は記録できない（翌日の「おはよう」になる）。
 */
public final class WakeSleepButton {

    private WakeSleepButton() {
    }

    /**
     * いま左上のボタンが表す種別。
     *
     * @param wakeRecorded 今日の起床を記録済みか
     */
    public static CareType resolve(boolean wakeRecorded) {
        return wakeRecorded ? CareType.SLEEP : CareType.WAKE;
    }
}
