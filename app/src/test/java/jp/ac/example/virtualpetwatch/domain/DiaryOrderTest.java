package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class DiaryOrderTest {

    @Test
    public void いま押した記録がいちばん上に来る() {
        Map<String, Long> at = new HashMap<>();
        at.put("wake", 1_000L);
        at.put("meal", 5_000L); // 押し直して時刻が新しくなった記録
        at.put("walk", 3_000L);
        assertEquals(Arrays.asList("meal", "walk", "wake"), DiaryOrder.newestFirst(at.keySet(), at::get));
    }

    @Test
    public void 同じ時刻でも並びが決まっている() {
        assertEquals(DiaryOrder.newestFirst(Arrays.asList("wake", "meal"), key -> 1L),
                DiaryOrder.newestFirst(Arrays.asList("meal", "wake"), key -> 1L));
    }
}
