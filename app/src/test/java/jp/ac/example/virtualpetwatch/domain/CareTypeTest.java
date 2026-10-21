package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CareTypeTest {

    @Test
    public void idsMatchFirestoreValues() {
        assertEquals("wake", CareType.WAKE.getId());
        assertEquals("meal", CareType.MEAL.getId());
        assertEquals("walk", CareType.WALK.getId());
        assertEquals("sleep", CareType.SLEEP.getId());
        assertEquals("medicine", CareType.MEDICINE.getId());
    }

    @Test
    public void fromIdRoundTrips() {
        for (CareType type : CareType.values()) {
            assertEquals(type, CareType.fromId(type.getId()));
        }
    }

    @Test
    public void fromIdRejectsUnknownAndNull() {
        assertNull(CareType.fromId("snack"));
        assertNull(CareType.fromId(""));
        assertNull(CareType.fromId(null));
    }
}
