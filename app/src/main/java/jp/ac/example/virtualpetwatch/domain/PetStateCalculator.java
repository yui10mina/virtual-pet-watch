package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * 当日の行動記録と現在時刻からペットの状態を決める。
 *
 * <pre>
 *   おやすみ記録あり                        → SLEEPING
 *   朝（5:00〜9:59）で起床記録なし           → WAKING（起床予定の前後を問わない）
 *   朝以外で起床前（起床予定より早く、起床記録なし） → SLEEPING
 *   ごはん予定を過ぎて未記録                 → HUNGRY
 *   それ以外                                → NORMAL
 * </pre>
 * 優先順は docs/ui-proposal §3.3（記録直後の表示は画面側で重ねる）。
 * 状態は「お世話を待っているか」だけを表し、健康状態の推測には使わない。
 */
public final class PetStateCalculator {

    private final Map<CareType, RoutineSchedule> routines;

    /** 既定の生活リズムで計算する。 */
    public PetStateCalculator() {
        this(defaultRoutines());
    }

    /** 家族が設定した生活リズムで計算する。無い種別は既定値で補う。 */
    public PetStateCalculator(Map<CareType, RoutineSchedule> routines) {
        Map<CareType, RoutineSchedule> merged = defaultRoutines();
        if (routines != null) {
            for (Map.Entry<CareType, RoutineSchedule> entry : routines.entrySet()) {
                if (entry.getValue() != null) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
        }
        this.routines = merged;
    }

    public PetState calculate(LocalTime now, Set<CareType> recordedToday) {
        if (recordedToday.contains(CareType.SLEEP)) {
            return PetState.SLEEPING;
        }
        if (!recordedToday.contains(CareType.WAKE) && TimeOfDay.from(now) == TimeOfDay.MORNING) {
            return PetState.WAKING;
        }
        LocalTime wakeAt = routines.get(CareType.WAKE).getExpectedTime();
        if (!recordedToday.contains(CareType.WAKE) && now.isBefore(wakeAt)) {
            return PetState.SLEEPING;
        }
        LocalTime mealAt = routines.get(CareType.MEAL).getExpectedTime();
        if (!recordedToday.contains(CareType.MEAL) && !now.isBefore(mealAt)) {
            return PetState.HUNGRY;
        }
        return PetState.NORMAL;
    }

    private static Map<CareType, RoutineSchedule> defaultRoutines() {
        Map<CareType, RoutineSchedule> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            map.put(type, RoutineSchedule.defaultFor(type));
        }
        return map;
    }
}
