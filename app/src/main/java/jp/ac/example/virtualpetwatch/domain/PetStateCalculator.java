package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;
import java.util.Map;
import java.util.Set;

/**
 * 当日の行動記録と現在時刻からペットの状態を決める。
 *
 * <pre>
 *   おやすみ記録あり                        → SLEEPING
 *   朝（5:00〜9:59）で起床記録なし           → WAKING（起床予定の前後を問わない）
 *   朝以外で起床前（起床予定より早く、起床記録なし） → SLEEPING
 *   直近の過ぎたごはんの枠が未記録            → HUNGRY
 *   それ以外                                → NORMAL
 * </pre>
 * 優先順は docs/ui-proposal §3.3（記録直後の表示は画面側で重ねる）。
 * 空腹は「直近の過ぎた枠」だけで決める（{@link Routines#targetSlot} と同じ規則。
 * 朝を飛ばして昼を記録しても一日中空腹のままにしない）。
 * 状態は「お世話を待っているか」だけを表し、健康状態の推測には使わない。
 */
public final class PetStateCalculator {

    private final Routines routines;

    /** 既定の生活リズムで計算する。 */
    public PetStateCalculator() {
        this(Routines.defaults());
    }

    /** 家族が設定した生活リズムで計算する。 */
    public PetStateCalculator(Routines routines) {
        this.routines = routines == null ? Routines.defaults() : routines;
    }

    /** 1 枠だけの旧形式から（無い種別は既定値で補う）。 */
    public PetStateCalculator(Map<CareType, RoutineSchedule> routines) {
        this(Routines.ofSingle(routines));
    }

    /**
     * @param recordedSlotKeys 当日に記録した枠の識別子（"wake", "meal", "meal_1" …）
     */
    public PetState calculate(LocalTime now, Set<String> recordedSlotKeys) {
        if (recordedType(recordedSlotKeys, CareType.SLEEP)) {
            return PetState.SLEEPING;
        }
        boolean woke = recordedType(recordedSlotKeys, CareType.WAKE);
        if (!woke && TimeOfDay.from(now) == TimeOfDay.MORNING) {
            return PetState.WAKING;
        }
        LocalTime wakeAt = routines.first(CareType.WAKE).getExpectedTime();
        if (!woke && now.isBefore(wakeAt)) {
            return PetState.SLEEPING;
        }
        RoutineSchedule meal = routines.latestDue(CareType.MEAL, now);
        if (meal != null && !recordedSlotKeys.contains(meal.slotKey())) {
            return PetState.HUNGRY;
        }
        return PetState.NORMAL;
    }

    /** その種別のどの枠かが記録されているか。 */
    public static boolean recordedType(Set<String> recordedSlotKeys, CareType type) {
        for (String key : recordedSlotKeys) {
            SlotKey parsed = SlotKey.parse(key);
            if (parsed != null && parsed.getType() == type) {
                return true;
            }
        }
        return false;
    }
}
