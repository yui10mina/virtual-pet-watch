package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RoutinesTest {

    private static RoutineSchedule meal(int hour) {
        return new RoutineSchedule(CareType.MEAL, LocalTime.of(hour, 0), 60, true, true);
    }

    private static Set<String> recorded(String... keys) {
        return new HashSet<>(Arrays.asList(keys));
    }

    /** 3 食（08:00 / 12:00 / 18:00） */
    private final Routines threeMeals = Routines.of(Collections.singletonMap(
            CareType.MEAL, Arrays.asList(meal(8), meal(12), meal(18))));

    @Test
    public void defaultsHaveThreeMealsAndOneSlotForOthers() {
        Routines routines = Routines.defaults();
        for (CareType type : CareType.values()) {
            assertEquals(type == CareType.MEAL ? 3 : 1, routines.slotsOf(type).size());
            assertEquals(type.getId(), routines.first(type).slotKey());
        }
        assertEquals(CareType.values().length + 2, routines.all().size());
        // 既定の 3 食: 確認のお知らせは朝だけ、ペットのおねがいは 3 回とも
        List<RoutineSchedule> meals = routines.slotsOf(CareType.MEAL);
        assertEquals(LocalTime.of(12, 0), meals.get(1).getExpectedTime());
        assertEquals(LocalTime.of(18, 0), meals.get(2).getExpectedTime());
        assertTrue(meals.get(0).isEnabled());
        assertFalse(meals.get(1).isEnabled());
        assertTrue(meals.get(2).isPromptEnabled());
    }

    @Test
    public void reindexesSlotsByPosition() {
        List<RoutineSchedule> slots = threeMeals.slotsOf(CareType.MEAL);
        assertEquals("meal", slots.get(0).slotKey());
        assertEquals("meal_1", slots.get(1).slotKey());
        assertEquals("meal_2", slots.get(2).slotKey());
        assertEquals(LocalTime.of(12, 0), threeMeals.find("meal_1").getExpectedTime());
        assertNull(threeMeals.find("meal_3"));
        assertNull(threeMeals.find("snack"));
    }

    @Test
    public void missingTypesFallBackToDefaults() {
        assertEquals(LocalTime.of(7, 30), threeMeals.first(CareType.WAKE).getExpectedTime());
        assertEquals(LocalTime.of(8, 30), threeMeals.first(CareType.MEDICINE).getExpectedTime());
    }

    @Test
    public void dropsSlotsBeyondMax() {
        Routines routines = Routines.of(Collections.singletonMap(
                CareType.MEAL, Arrays.asList(meal(6), meal(9), meal(12), meal(15), meal(18))));
        assertEquals(4, routines.slotsOf(CareType.MEAL).size());
        // 起床・おやすみの設定は 1 枠だけ（昼寝の記録は枠の設定とは別に、記録側で wake_1 … を使う）
        Routines wake = Routines.of(Collections.singletonMap(CareType.WAKE, Arrays.asList(
                new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 0), 60, true, true),
                new RoutineSchedule(CareType.WAKE, LocalTime.of(9, 0), 60, true, true))));
        assertEquals(1, wake.slotsOf(CareType.WAKE).size());
        assertTrue(wake.isValid());
    }

    @Test
    public void singleSlotTypeAlwaysTargetsThatSlot() {
        Routines routines = Routines.defaults();
        assertEquals("walk", routines.targetSlot(CareType.WALK, LocalTime.of(6, 0), recorded()).slotKey());
        assertEquals("walk", routines.targetSlot(CareType.WALK, LocalTime.of(23, 0), recorded("walk")).slotKey());
    }

    @Test
    public void targetsLatestDueSlotWhenUnrecorded() {
        // 9:00: 朝ごはん（08:00）が過ぎて未記録 → 朝ごはん
        assertEquals("meal", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(9, 0), recorded()).slotKey());
        // 11:30: まだ朝ごはんが未記録なら（昼に近くても）朝ごはん扱い
        assertEquals("meal", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(11, 30), recorded()).slotKey());
        // 15:30: 昼（12:00）が未記録なら昼。夕方に近くても昼
        assertEquals("meal_1", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(15, 30), recorded("meal")).slotKey());
        // 19:00: 夕ごはん（18:00）が未記録 → 夕ごはん
        assertEquals("meal_2", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(19, 0), recorded("meal", "meal_1")).slotKey());
    }

    @Test
    public void targetsNearestSlotWhenLatestDueIsRecorded() {
        // 8:10: 朝ごはん記録済み → 一番近い枠（朝）。再度押すと時刻の更新になる
        assertEquals("meal", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(8, 10), recorded("meal")).slotKey());
        // 11:30: 朝は記録済み、昼（12:00）が近い → 昼（ボタンは紺に戻る）
        assertEquals("meal_1", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(11, 30), recorded("meal")).slotKey());
        // 7:00: まだどの枠も過ぎていない → 一番近い朝
        assertEquals("meal", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(7, 0), recorded()).slotKey());
        // 10:00: 朝記録済み。08:00 と 12:00 が同じ近さ → 早い方（朝）
        assertEquals("meal", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(10, 0), recorded("meal")).slotKey());
        // 13:00: 朝を飛ばして昼を記録済み → 直近の過ぎた枠（昼）は記録済みなので一番近い昼
        assertEquals("meal_1", threeMeals.targetSlot(CareType.MEAL, LocalTime.of(13, 0), recorded("meal_1")).slotKey());
    }

    @Test
    public void latestDueIsNullBeforeFirstSlot() {
        assertNull(threeMeals.latestDue(CareType.MEAL, LocalTime.of(7, 59)));
        assertEquals("meal", threeMeals.latestDue(CareType.MEAL, LocalTime.of(8, 0)).slotKey());
        assertEquals("meal_2", threeMeals.latestDue(CareType.MEAL, LocalTime.of(23, 59)).slotKey());
    }

    @Test
    public void validityChecksSlotCounts() {
        assertTrue(threeMeals.isValid());
        Map<CareType, List<RoutineSchedule>> map = new EnumMap<>(CareType.class);
        map.put(CareType.WAKE, Arrays.asList(
                new RoutineSchedule(CareType.WAKE, LocalTime.of(7, 0), 60, true, true),
                new RoutineSchedule(CareType.WAKE, LocalTime.of(9, 0), 60, true, true)));
        // 起床の設定は 1 枠だけ。2 つ目は読み込み時に捨てるので、組み立て後は常に妥当
        assertEquals(1, Routines.of(map).slotsOf(CareType.WAKE).size());
        assertTrue(Routines.of(map).isValid());
    }
}
