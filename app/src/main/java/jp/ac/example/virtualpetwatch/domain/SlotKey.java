package jp.ac.example.virtualpetwatch.domain;

import java.util.Objects;

/**
 * 生活リズムの「時刻の枠」の識別子（Firestore の {@code careEvents.routineId}、
 * {@code dailySummaries.routineStatus} のキー、{@code notifications.routineId}）。
 *
 * <p>先頭の枠は種別そのもの（{@code meal}）、2 つ目以降は {@code meal_1}〜{@code meal_3}。
 * functions/src/domain/routine.ts の {@code slotKey} / {@code parseSlotKey} と同じ規則。
 */
public final class SlotKey {

    /** 1 種別に持てる枠の最大数（firestore.rules の validSlots と同じ） */
    public static final int MAX_SLOTS = 4;

    private final CareType type;
    private final int index;

    public SlotKey(CareType type, int index) {
        if (type == null) {
            throw new IllegalArgumentException("type は必須です");
        }
        if (index < 0 || index >= MAX_SLOTS) {
            throw new IllegalArgumentException("index は 0〜" + (MAX_SLOTS - 1) + " の範囲で指定してください");
        }
        this.type = type;
        this.index = index;
    }

    /** その種別が持てる枠の数。起床とおやすみは 1 日 1 回なので 1 つだけ。 */
    public static int maxSlotsFor(CareType type) {
        return type == CareType.WAKE || type == CareType.SLEEP ? 1 : MAX_SLOTS;
    }

    public static String of(CareType type, int index) {
        return new SlotKey(type, index).toString();
    }

    /** "meal" / "meal_2" を読む。種別が未知、添字が範囲外、形式違いは null。 */
    public static SlotKey parse(String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        int underscore = key.indexOf('_');
        String typeId = underscore < 0 ? key : key.substring(0, underscore);
        CareType type = CareType.fromId(typeId);
        if (type == null) {
            return null;
        }
        if (underscore < 0) {
            return new SlotKey(type, 0);
        }
        String rest = key.substring(underscore + 1);
        if (rest.length() != 1 || rest.charAt(0) < '1' || rest.charAt(0) > '9') {
            return null;
        }
        int index = rest.charAt(0) - '0';
        if (index >= MAX_SLOTS) {
            return null;
        }
        return new SlotKey(type, index);
    }

    public CareType getType() {
        return type;
    }

    public int getIndex() {
        return index;
    }

    @Override
    public String toString() {
        return index == 0 ? type.getId() : type.getId() + "_" + index;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SlotKey)) {
            return false;
        }
        SlotKey other = (SlotKey) o;
        return type == other.type && index == other.index;
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, index);
    }
}
