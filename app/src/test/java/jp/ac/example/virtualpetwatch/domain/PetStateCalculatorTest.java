package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public class PetStateCalculatorTest {

    private final PetStateCalculator calculator = new PetStateCalculator();

    private static Set<CareType> done(CareType... types) {
        return types.length == 0 ? EnumSet.noneOf(CareType.class) : EnumSet.copyOf(Arrays.asList(types));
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
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(6, 0), done(CareType.WAKE)));
    }

    @Test
    public void normalBetweenWakeAndMeal() {
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(7, 45), done(CareType.WAKE)));
    }

    @Test
    public void hungryAfterMealTimeWithoutMeal() {
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(8, 0), done(CareType.WAKE)));
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(12, 0), done(CareType.WAKE)));
    }

    @Test
    public void hungryEvenIfWakeNotRecordedAfterMorning() {
        // 起床を押し忘れても、朝を過ぎれば寝ている扱いにはしない（ごはん予定を過ぎていれば空腹）
        assertEquals(PetState.HUNGRY, calculator.calculate(LocalTime.of(10, 0), done()));
    }

    @Test
    public void normalAfterMeal() {
        assertEquals(PetState.NORMAL, calculator.calculate(LocalTime.of(12, 0), done(CareType.WAKE, CareType.MEAL)));
    }

    @Test
    public void sleepingOnceSleepRecordedRegardlessOfTime() {
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(10, 0), done(CareType.SLEEP)));
        assertEquals(PetState.SLEEPING, calculator.calculate(LocalTime.of(22, 0),
                done(CareType.WAKE, CareType.MEAL, CareType.WALK, CareType.SLEEP)));
    }

    @Test
    public void customRoutinesChangeThresholds() {
        Map<CareType, RoutineSchedule> routines = new EnumMap<>(CareType.class);
        routines.put(CareType.MEAL, new RoutineSchedule(CareType.MEAL, LocalTime.of(12, 0), 60, true, true));
        PetStateCalculator custom = new PetStateCalculator(routines);

        assertEquals(PetState.NORMAL, custom.calculate(LocalTime.of(11, 59), done(CareType.WAKE)));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(12, 0), done(CareType.WAKE)));
    }

    @Test
    public void missingCustomRoutinesFallBackToDefaults() {
        PetStateCalculator custom = new PetStateCalculator(new EnumMap<>(CareType.class));
        assertEquals(PetState.SLEEPING, custom.calculate(LocalTime.of(3, 0), done()));
        assertEquals(PetState.HUNGRY, custom.calculate(LocalTime.of(10, 0), done(CareType.WAKE)));
    }
}
