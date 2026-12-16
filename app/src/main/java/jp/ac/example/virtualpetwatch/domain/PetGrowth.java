package jp.ac.example.virtualpetwatch.domain;

/**
 * 成長ポイントの合計から、ペットの段階を決める。
 *
 * <p>合計はサーバー（functions/src/domain/growth.ts）が記録から数える。ここは「何点で育つか」だけを持つ。
 * 点数は本人に見せない（達成の度合いで評価されている感じを出さない）。近づいたら言葉で伝える。
 */
public final class PetGrowth {

    /** 進化する点数。1 日 6 回なら 10 日、4 回なら 15 日（班の決定 2026-12-16） */
    public static final int GROW_POINTS = 60;

    public enum Stage {
        YOUNG,
        /** もうすぐ育つ（残り 2 割）。見た目は YOUNG のまま、言葉だけ変える */
        SOON,
        GROWN
    }

    private PetGrowth() {
    }

    /** @param growPoints 進化する点数（ふつうは {@link #GROW_POINTS}。デモでは小さくできる） */
    public static Stage stageOf(long points, int growPoints) {
        if (points >= growPoints) {
            return Stage.GROWN;
        }
        return points * 5 >= growPoints * 4L ? Stage.SOON : Stage.YOUNG;
    }
}
