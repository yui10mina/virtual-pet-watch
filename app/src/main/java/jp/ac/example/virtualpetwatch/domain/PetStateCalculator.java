package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalTime;
import java.util.Map;
import java.util.Set;

/**
 * 当日の行動記録と現在時刻からペットの状態を決める。
 *
 * <pre>
 *   いま寝ている（最後に押したのが おやすみ）   → SLEEPING（昼寝も同じ。起きたらまた起きる）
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
     * 「寝ているか」を記録の種類だけで決める版（おやすみの記録があれば寝ている）。
     * 昼寝の寝起きを区別するには {@link #calculate(LocalTime, Set, boolean)} を使う。
     */
    public PetState calculate(LocalTime now, Set<String> recordedSlotKeys) {
        return calculate(now, recordedSlotKeys, recordedType(recordedSlotKeys, CareType.SLEEP));
    }

    /**
     * @param recordedSlotKeys 当日に記録した枠の識別子（"wake", "meal", "meal_1" …）
     * @param asleep           いま寝ているか（今日最後に押した起床／就寝が「おやすみ」）
     */
    public PetState calculate(LocalTime now, Set<String> recordedSlotKeys, boolean asleep) {
        if (asleep) {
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
        // 枠の識別子で引くので、家族がその日に時刻を差し替えると、古い枠の記録は数えない（その日だけ空腹に戻りうる。許容）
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
