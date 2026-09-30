package jp.ac.example.virtualpetwatch.domain;

/**
 * ペットの表示状態。行動記録と時刻から決定的に決める（生成 AI は使わない）。
 * 健康状態の推測値ではない。
 */
public enum PetState {
    /** 朝で、まだ「おはよう」をもらっていない（起床予定の前後を問わない） */
    WAKING,
    /** お世話（主にごはん）を待っている */
    HUNGRY,
    /** お世話済みで元気 */
    NORMAL,
    /** 就寝中（おやすみ記録後、または起床前） */
    SLEEPING
}
