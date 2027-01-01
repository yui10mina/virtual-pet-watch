package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RoomItemsTest {

    @Test
    public void はじめは何も無い() {
        assertEquals(0, RoomItems.countFor(0));
        assertEquals(0, RoomItems.countFor(9));
    }

    @Test
    public void 十点ごとに一つ増える() {
        assertEquals(1, RoomItems.countFor(10));
        assertEquals(1, RoomItems.countFor(19));
        assertEquals(2, RoomItems.countFor(20));
        assertEquals(3, RoomItems.countFor(30));
        assertEquals(4, RoomItems.countFor(40));
        assertEquals(5, RoomItems.countFor(50));
    }

    @Test
    public void 六十点は進化の番なので増えない() {
        assertEquals(5, RoomItems.countFor(60));
        assertEquals(5, RoomItems.countFor(69));
    }

    @Test
    public void 七十点で六つそろい_それ以上は増えない() {
        assertEquals(6, RoomItems.countFor(70));
        assertEquals(6, RoomItems.countFor(1000));
    }

    @Test
    public void 見つける順は_花_ふうりん_だるま_こま_まねきねこ_ざぶとん() {
        RoomItems.Item[] order = RoomItems.Item.values();
        assertEquals(RoomItems.Item.FLOWER, order[0]);
        assertEquals(RoomItems.Item.WIND_CHIME, order[1]);
        assertEquals(RoomItems.Item.DARUMA, order[2]);
        assertEquals(RoomItems.Item.SPINNING_TOP, order[3]);
        assertEquals(RoomItems.Item.LUCKY_CAT, order[4]);
        assertEquals(RoomItems.Item.CUSHION, order[5]);
    }

    @Test
    public void 数から_部屋にあるかが分かる() {
        assertFalse(RoomItems.has(0, RoomItems.Item.FLOWER));
        assertTrue(RoomItems.has(1, RoomItems.Item.FLOWER));
        assertFalse(RoomItems.has(1, RoomItems.Item.WIND_CHIME));
        assertTrue(RoomItems.has(6, RoomItems.Item.CUSHION));
        assertFalse(RoomItems.has(5, RoomItems.Item.CUSHION));
    }
}
