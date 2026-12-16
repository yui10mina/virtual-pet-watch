package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PetGrowthTest {

    @Test
    public void 六十点で育つ() {
        assertEquals(PetGrowth.Stage.YOUNG, PetGrowth.stageOf(0, PetGrowth.GROW_POINTS));
        assertEquals(PetGrowth.Stage.YOUNG, PetGrowth.stageOf(47, PetGrowth.GROW_POINTS));
        assertEquals(PetGrowth.Stage.SOON, PetGrowth.stageOf(48, PetGrowth.GROW_POINTS));
        assertEquals(PetGrowth.Stage.SOON, PetGrowth.stageOf(59, PetGrowth.GROW_POINTS));
        assertEquals(PetGrowth.Stage.GROWN, PetGrowth.stageOf(60, PetGrowth.GROW_POINTS));
        assertEquals(PetGrowth.Stage.GROWN, PetGrowth.stageOf(1000, PetGrowth.GROW_POINTS));
    }

    @Test
    public void デモ用に少ない点数でも育つ() {
        assertEquals(PetGrowth.Stage.YOUNG, PetGrowth.stageOf(2, 3));
        assertEquals(PetGrowth.Stage.GROWN, PetGrowth.stageOf(3, 3));
    }
}
