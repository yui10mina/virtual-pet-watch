package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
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
    public void defaultsHaveOneSlotPerType() {
        Routines routines = Routines.defaults();
        for (CareType type : CareType.values()) {
            assertEquals(1, routines.slotsOf(type).size());
            assertEquals(type.getId(), routines.first(type).slotKey());
        }
        assertEquals(CareType.values().length, routines.all().size());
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
                CareType.MEAL, Arrays.asList(meal(6), meal(9), meal(12), meal(15), meal(18), meal(21))));
        assertEquals(5, routines.slotsOf(CareType.MEAL).size());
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

    private static Map<String, LocalTime> at(Object... keyTimes) {
        Map<String, LocalTime> map = new HashMap<>();
        for (int i = 0; i < keyTimes.length; i += 2) {
            map.put((String) keyTimes[i], (LocalTime) keyTimes[i + 1]);
        }
        return map;
    }

    @Test
    public void recordsEveryMealEvenWithOneConfiguredSlot() {
        Routines one = Routines.defaults();
        // 朝: 未記録の枠へ。50 分後の押し直しは同じ記録（時刻の更新）
        assertEquals("meal", one.recordKey(CareType.MEAL, LocalTime.of(7, 30), at()));
        assertEquals("meal", one.recordKey(CareType.MEAL, LocalTime.of(8, 20), at("meal", LocalTime.of(7, 30))));
        // 昼・晩・夜食: 1 時間以上あけて押せば次の記録（設定は 1 枠のまま）
        assertEquals("meal_1", one.recordKey(CareType.MEAL, LocalTime.of(12, 30), at("meal", LocalTime.of(7, 30))));
        assertEquals("meal_2", one.recordKey(CareType.MEAL, LocalTime.of(18, 30),
                at("meal", LocalTime.of(7, 30), "meal_1", LocalTime.of(12, 30))));
        assertEquals("meal_3", one.recordKey(CareType.MEAL, LocalTime.of(21, 0),
                at("meal", LocalTime.of(7, 30), "meal_1", LocalTime.of(12, 30), "meal_2", LocalTime.of(18, 30))));
        // 次の記録を作った直後の二度押しは、その記録の更新（新しい記録は増えない）
        assertEquals("meal_1", one.recordKey(CareType.MEAL, LocalTime.of(12, 31),
                at("meal", LocalTime.of(7, 30), "meal_1", LocalTime.of(12, 30))));
        // 5 回目も記録できる。6 回目は一番新しい記録の更新（1 日 5 回まで）
        assertEquals("meal_4", one.recordKey(CareType.MEAL, LocalTime.of(23, 0),
                at("meal", LocalTime.of(7, 30), "meal_1", LocalTime.of(12, 30), "meal_2", LocalTime.of(18, 30), "meal_3", LocalTime.of(21, 0))));
        assertEquals("meal_4", one.recordKey(CareType.MEAL, LocalTime.of(23, 50),
                at("meal", LocalTime.of(7, 30), "meal_1", LocalTime.of(12, 30), "meal_2", LocalTime.of(18, 30), "meal_3", LocalTime.of(21, 0), "meal_4", LocalTime.of(22, 30))));
    }

    @Test
    public void recordKeyFollowsConfiguredSlotsByTime() {
        // 3 食の設定: 朝を記録後、昼は近い枠（meal_1）へ。昼を記録後の 15 時の間食は次の空き（meal_2）
        assertEquals("meal", threeMeals.recordKey(CareType.MEAL, LocalTime.of(8, 40), at("meal", LocalTime.of(8, 10))));
        assertEquals("meal_1", threeMeals.recordKey(CareType.MEAL, LocalTime.of(11, 30), at("meal", LocalTime.of(8, 10))));
        assertEquals("meal_2", threeMeals.recordKey(CareType.MEAL, LocalTime.of(15, 0),
                at("meal", LocalTime.of(8, 10), "meal_1", LocalTime.of(12, 30))));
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
