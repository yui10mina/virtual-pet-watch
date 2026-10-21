package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class PetStateCalculatorTest {

    private final PetStateCalculator calculator = new PetStateCalculator();

    private static Set<String> done(String... keys) {
        return new HashSet<>(Arrays.asList(keys));
    }

    @Test
    public void wakingInTheMorningWithoutWakeRecord() {
        // 朝は起床予定の前でも後でも「おはよう！起きたかな？」（資料 §3.3）
        assertEquals(PetState.WAKING, calculator.calculate(LocalTime.of(6, 0), done()));
        assertEquals(PetState.WAKING, calculator.calculate(LocalTime.of(9, 59), done()));
    }

    @Test
    public void sleepingBeforeWakeTimeOutsideMorning() {
        // 深夜は起床予定より前なので寝ている
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(3, 0), done()));
    }

    @Test
    public void normalBeforeWakeTimeIfAlreadyWoke() {
        // 早起きして起床を押した場合は起きている
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(6, 0), done("wake")));
    }

    @Test
    public void normalBetweenWakeAndMeal() {
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(7, 45), done("wake")));
    }

    @Test
    public void hungryAfterMealTimeWithoutMeal() {
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(8, 0), done("wake")));
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(12, 0), done("wake")));
    }

    @Test
    public void hungryEvenIfWakeNotRecordedAfterMorning() {
        // 起床を押し忘れても、朝を過ぎれば寝ている扱いにはしない（ごはん予定を過ぎていれば空腹）
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(10, 0), done()));
    }

    @Test
    public void normalAfterMeal() {
        // 既定はごはん 3 枠（8:00 / 12:00 / 18:00）。朝を記録すれば昼の予定までは平常
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(11, 59), done("wake", "meal")));
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(12, 0), done("wake", "meal")));
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(12, 0), done("wake", "meal", "meal_1")));
    }

    @Test
    public void sleepingOnceSleepRecordedRegardlessOfTime() {
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(10, 0), done("sleep")));
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(22, 0),
                done("wake", "meal", "walk", "sleep")));
    }

    @Test
    public void customRoutinesChangeThresholds() {
        Map<CareType, RoutineSchedule> routines = new EnumMap<>(CareType.class);
        routines.put(CareType.MEAL, new RoutineSchedule(CareType.MEAL, LocalTime.of(12, 0), 60, true, true));
        PetStateCalculator custom = new PetStateCalculator(routines);

        assertEquals(PetState.NORMAL, custom.calculate(LocalTime.of(11, 59), done("wake")));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(12, 0), done("wake")));
    }

    @Test
    public void missingCustomRoutinesFallBackToDefaults() {
        PetStateCalculator custom = new PetStateCalculator(new EnumMap<>(CareType.class));
        assertEquals(PetState.SLEEPING, custom.calculate(LocalTime.of(3, 0), done()));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(10, 0), done("wake")));
    }

    @Test
    public void hungryAgainForEachMealSlot() {
        Routines threeMeals = Routines.of(Collections.singletonMap(CareType.MEAL, Arrays.asList(
                new RoutineSchedule(CareType.MEAL, LocalTime.of(8, 0), 60, true, true),
                new RoutineSchedule(CareType.MEAL, LocalTime.of(12, 0), 60, true, true),
                new RoutineSchedule(CareType.MEAL, LocalTime.of(18, 0), 60, true, true))));
        PetStateCalculator custom = new PetStateCalculator(threeMeals);

        // 朝ごはんを記録 → 昼の予定までは満腹、昼の予定を過ぎると再び空腹、昼を記録で満腹
        assertEquals(PetState.NORMAL, custom.calculate(LocalTime.of(11, 0), done("wake", "meal")));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(12, 0), done("wake", "meal")));
        assertEquals(PetState.NORMAL, custom.calculate(LocalTime.of(12, 30), done("wake", "meal", "meal_1")));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(18, 0), done("wake", "meal", "meal_1")));
    }

    @Test
    public void skippedEarlierMealDoesNotKeepPetHungry() {
        Routines threeMeals = Routines.of(Collections.singletonMap(CareType.MEAL, Arrays.asList(
                new RoutineSchedule(CareType.MEAL, LocalTime.of(8, 0), 60, true, true),
                new RoutineSchedule(CareType.MEAL, LocalTime.of(12, 0), 60, true, true))));
        PetStateCalculator custom = new PetStateCalculator(threeMeals);
        // 朝を飛ばして昼を記録 → 直近の過ぎた枠（昼）が記録済みなので空腹ではない
        assertEquals(PetState.NORMAL, custom.calculate(LocalTime.of(13, 0), done("wake", "meal_1")));
    }

    @Test
    public void napSleepsAndWakesAgain() {
        // 昼寝: おやすみを押したら寝て、おはようを押したら起きる（記録の有無ではなく最後に押した方で決める）
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(13, 0), done("wake", "meal", "sleep"), true));
        // 既定のごはんは 3 枠なので、昼（meal_1）も記録済みにしておく
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(14, 30), done("wake", "meal", "meal_1", "sleep", "wake_1"), false));
    }

    @Test
    public void anySlotOfWakeOrSleepCounts() {
        assertEquals(true, PetStateCalculator.recordedType(done("meal_1", "wake"), CareType.WAKE));
        assertEquals(false, PetStateCalculator.recordedType(done("meal_1"), CareType.WAKE));
        assertEquals(true, PetStateCalculator.recordedType(done("meal_2"), CareType.MEAL));
    }
}
