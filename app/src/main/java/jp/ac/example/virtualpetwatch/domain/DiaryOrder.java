package jp.ac.example.virtualpetwatch.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.ToLongFunction;

/** 本人画面の日記の並び。新しい順（同じ時刻なら、識別子の順で決めて入れ替わらないようにする）。 */
public final class DiaryOrder {

    private DiaryOrder() {
    }

    public static List<String> newestFirst(Collection<String> slotKeys, ToLongFunction<String> recordedMillis) {
        List<String> keys = new ArrayList<>(slotKeys);
        keys.sort((a, b) -> {
            int byTime = Long.compare(recordedMillis.applyAsLong(b), recordedMillis.applyAsLong(a));
            return byTime != 0 ? byTime : b.compareTo(a);
        });
        return keys;
    }
}
