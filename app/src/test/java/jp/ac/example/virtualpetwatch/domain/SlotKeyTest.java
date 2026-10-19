package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SlotKeyTest {

    @Test
    public void firstSlotIsTheTypeIdItself() {
        assertEquals("meal", SlotKey.of(CareType.MEAL, 0));
        assertEquals("meal_1", SlotKey.of(CareType.MEAL, 1));
        assertEquals("medicine_3", SlotKey.of(CareType.MEDICINE, 3));
    }

    @Test
    public void parseRoundTrips() {
        for (CareType type : CareType.values()) {
            for (int i = 0; i < SlotKey.MAX_SLOTS; i++) {
                SlotKey key = SlotKey.parse(SlotKey.of(type, i));
                assertEquals(type, key.getType());
                assertEquals(i, key.getIndex());
            }
        }
    }

    @Test
    public void parseRejectsGarbage() {
        assertNull(SlotKey.parse(null));
        assertNull(SlotKey.parse(""));
        assertNull(SlotKey.parse("snack"));
        assertNull("添字 0 は書かない", SlotKey.parse("meal_0"));
        assertNull("上限は 3", SlotKey.parse("meal_4"));
        assertNull(SlotKey.parse("meal_"));
        assertNull(SlotKey.parse("meal_x"));
        assertNull(SlotKey.parse("meal_1_2"));
    }

    @Test
    public void wakeAndSleepHaveOneSlot() {
        assertEquals(1, SlotKey.maxSlotsFor(CareType.WAKE));
        assertEquals(1, SlotKey.maxSlotsFor(CareType.SLEEP));
        assertEquals(4, SlotKey.maxSlotsFor(CareType.MEAL));
        assertEquals(4, SlotKey.maxSlotsFor(CareType.MEDICINE));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsIndexBeyondMax() {
        new SlotKey(CareType.MEAL, 4);
    }
}
