package jp.ac.example.virtualpetwatch.domain;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * グループの生活リズム全体（種別ごとの時刻の枠の並び）。
 *
 * <p>どの種別も必ず 1 つ以上の枠を持つ（無い種別は {@link RoutineSchedule#defaultFor} で補う）。
 * 枠の添字はこの並びの位置で、{@link RoutineSchedule#slotKey()} がそのまま
 * careEvents.routineId / routineStatus のキーになる。
 *
 * <p>本人のボタンがどの枠に記録するかは {@link #recordKey}（枠の選び方は {@link #targetSlot}:
 * 「直近の過ぎた枠が未記録ならそこ、そうでなければ一番近い枠」。埋まっていて 1 時間以上たっていれば次の空き）。
 * ペットの空腹（{@link PetStateCalculator}）とサーバーの petStateOf も同じ規則で、
 * 本人が押せばペットが満足する、という対応を崩さない。
 */
public final class Routines {

    private final Map<CareType, List<RoutineSchedule>> slots;

    private Routines(Map<CareType, List<RoutineSchedule>> slots) {
        this.slots = slots;
    }

    /** 全種別が既定の 1 枠。 */
    public static Routines defaults() {
        return new Routines(defaultMap());
    }

    /**
     * 種別ごとの枠の並びから作る。無い種別・空の並びは既定値で補い、添字は並びの位置に揃える。
     */
    public static Routines of(Map<CareType, ? extends List<RoutineSchedule>> source) {
        Map<CareType, List<RoutineSchedule>> merged = defaultMap();
        if (source != null) {
            for (Map.Entry<CareType, ? extends List<RoutineSchedule>> e : source.entrySet()) {
                List<RoutineSchedule> list = e.getValue();
                if (e.getKey() == null || list == null || list.isEmpty()) {
                    continue;
                }
                merged.put(e.getKey(), reindex(e.getKey(), list));
            }
        }
        return new Routines(merged);
    }

    /** 1 枠だけの旧形式（種別 → 予定）から作る。 */
    public static Routines ofSingle(Map<CareType, RoutineSchedule> source) {
        Map<CareType, List<RoutineSchedule>> map = new EnumMap<>(CareType.class);
        if (source != null) {
            for (Map.Entry<CareType, RoutineSchedule> e : source.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    map.put(e.getKey(), Collections.singletonList(e.getValue()));
                }
            }
        }
        return of(map);
    }

    /** この種別の枠（1 つ以上、添字順）。 */
    public List<RoutineSchedule> slotsOf(CareType type) {
        List<RoutineSchedule> list = slots.get(type);
        return list == null ? Collections.singletonList(RoutineSchedule.defaultFor(type)) : list;
    }

    /** 先頭の枠。 */
    public RoutineSchedule first(CareType type) {
        return slotsOf(type).get(0);
    }

    /** 全種別の全枠（種別順・添字順）。 */
    public List<RoutineSchedule> all() {
        List<RoutineSchedule> list = new ArrayList<>();
        for (CareType type : CareType.values()) {
            list.addAll(slotsOf(type));
        }
        return list;
    }

    /** 枠の識別子から枠を返す。無ければ null。 */
    public RoutineSchedule find(String slotKey) {
        SlotKey key = SlotKey.parse(slotKey);
        if (key == null) {
            return null;
        }
        List<RoutineSchedule> list = slotsOf(key.getType());
        return key.getIndex() < list.size() ? list.get(key.getIndex()) : null;
    }

    /**
     * いまボタンを押したらどの枠の記録になるか。
     *
     * <ol>
     *   <li>予定時刻を過ぎた枠のうち一番遅いもの（直近の過ぎた枠）が未記録なら、その枠</li>
     *   <li>そうでなければ、いまに一番近い枠（同じ近さなら早い方）</li>
     * </ol>
     * 1 枠だけの種別では常にその枠。確認の有無（enabled）は関係ない（枠はペットの生活の時刻）。
     *
     * @param recordedSlotKeys 当日すでに記録した枠の識別子
     */
    public RoutineSchedule targetSlot(CareType type, LocalTime now, Set<String> recordedSlotKeys) {
        RoutineSchedule latestDue = latestDue(type, now);
        if (latestDue != null && !recordedSlotKeys.contains(latestDue.slotKey())) {
            return latestDue;
        }
        return nearest(type, now);
    }

    /** 同じ枠への再タップを「時刻の更新」とみなす間隔。これより空けて押すと次の記録（次のごはん）になる */
    public static final Duration SAME_RECORD_WINDOW = Duration.ofMinutes(60);

    /**
     * いまボタンを押したらどの識別子の記録になるか（起床・おやすみ以外。それらは {@link WakeSleepButton}）。
     *
     * <ol>
     *   <li>この種別を 1 時間以内に記録していれば、その記録（時刻の更新。押し間違いの二度押しでも増えない）</li>
     *   <li>{@link #targetSlot} の枠が未記録なら、その枠</li>
     *   <li>その枠が 1 時間より前に記録済みなら、次の空き（設定の枠数より多く食べた分もそのまま記録する。1 日 5 回まで）</li>
     *   <li>4 つとも埋まっていれば、一番新しい記録を更新</li>
     * </ol>
     * 家族の設定が 1 枠でも、本人は食べるたびに記録できる（班の決定 2026-10-21。既定の回数は決めない）。
     *
     * @param recordedAt 当日の記録（枠の識別子 → 押した時刻）
     */
    public String recordKey(CareType type, LocalTime now, Map<String, LocalTime> recordedAt) {
        // この種別の一番新しい記録
        String latest = null;
        LocalTime latestAt = null;
        for (Map.Entry<String, LocalTime> e : recordedAt.entrySet()) {
            SlotKey key = SlotKey.parse(e.getKey());
            if (key != null && key.getType() == type && e.getValue() != null
                    && (latestAt == null || e.getValue().isAfter(latestAt))) {
                latest = e.getKey();
                latestAt = e.getValue();
            }
        }
        if (latest != null && Duration.between(latestAt, now).abs().compareTo(SAME_RECORD_WINDOW) <= 0) {
            return latest;
        }
        RoutineSchedule target = targetSlot(type, now, recordedAt.keySet());
        if (!recordedAt.containsKey(target.slotKey())) {
            return target.slotKey();
        }
        // 狙いの枠は 1 時間より前に記録済み。次から空きを探し、無ければ前の枠も見る
        int start = target.getIndex();
        for (int step = 1; step <= SlotKey.MAX_SLOTS; step++) {
            String key = SlotKey.of(type, (start + step) % SlotKey.MAX_SLOTS);
            if (!recordedAt.containsKey(key)) {
                return key;
            }
        }
        return latest;
    }

    /** 予定時刻を過ぎた（同時刻を含む）枠のうち一番遅いもの。まだ無ければ null。 */
    public RoutineSchedule latestDue(CareType type, LocalTime now) {
        RoutineSchedule latest = null;
        for (RoutineSchedule slot : slotsOf(type)) {
            if (now.isBefore(slot.getExpectedTime())) {
                continue;
            }
            if (latest == null || !slot.getExpectedTime().isBefore(latest.getExpectedTime())) {
                latest = slot;
            }
        }
        return latest;
    }

    /** いまに一番近い枠（同じ近さなら早い方）。 */
    public RoutineSchedule nearest(CareType type, LocalTime now) {
        RoutineSchedule best = null;
        long bestDistance = Long.MAX_VALUE;
        for (RoutineSchedule slot : slotsOf(type)) {
            long distance = Math.abs(Duration.between(slot.getExpectedTime(), now).toMinutes());
            if (best == null || distance < bestDistance
                    || (distance == bestDistance && slot.getExpectedTime().isBefore(best.getExpectedTime()))) {
                best = slot;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** 枠の数の上限内か（起床・おやすみは 1 つ、ほかは 5 つまで）。保存前の確認に使う */
    public boolean isValid() {
        for (CareType type : CareType.values()) {
            int size = slotsOf(type).size();
            if (size < 1 || size > SlotKey.maxSlotsFor(type)) {
                return false;
            }
        }
        return true;
    }

    private static Map<CareType, List<RoutineSchedule>> defaultMap() {
        Map<CareType, List<RoutineSchedule>> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            map.put(type, Collections.singletonList(RoutineSchedule.defaultFor(type)));
        }
        return map;
    }

    /** 並びの位置を添字にし、種別ごとの上限（起床・おやすみは 1 つ）を超える分は捨てる。 */
    private static List<RoutineSchedule> reindex(CareType type, List<RoutineSchedule> list) {
        List<RoutineSchedule> out = new ArrayList<>();
        for (RoutineSchedule slot : list) {
            if (slot == null || slot.getType() != type) {
                continue;
            }
            if (out.size() >= SlotKey.maxSlotsFor(type)) {
                break;
            }
            out.add(slot.withIndex(out.size()));
        }
        if (out.isEmpty()) {
            out.add(RoutineSchedule.defaultFor(type));
        }
        return Collections.unmodifiableList(out);
    }
}
