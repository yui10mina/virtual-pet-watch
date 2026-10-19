package jp.ac.example.virtualpetwatch.notify;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.PetStateCalculator;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.domain.SlotKey;

/**
 * おねがい通知に必要な情報の端末内の写し。
 *
 * アプリが起動していないとき（アラーム受信時・再起動時）にも、生活リズムと
 * 「今日もう記録したか」を判断できるように SharedPreferences に持つ。
 * 正本は Firestore で、PetActivity が購読のたびに更新する。
 *
 * <p>キーは時刻の枠の識別子（{@link SlotKey}: "meal", "meal_1" …）。先頭の枠は種別 ID と
 * 同じ文字列なので、1 枠だけだった頃の保存値もそのまま読める。
 */
public final class PromptStore {

    private static final String PREFS = "prompts";
    private static final String KEY_TIME = "time_";
    private static final String KEY_PROMPT = "prompt_";
    private static final String KEY_SLOT_COUNT = "slots_";
    private static final String KEY_RECORDED_DATE = "recorded_date";
    private static final String KEY_RECORDED_TYPES = "recorded_types";
    private static final String KEY_SNOOZE = "snooze_";
    private static final String KEY_NOTIFICATION_ASKED = "notification_asked";

    /** 「あとで」を押せる回数（1 日・枠ごと） */
    public static final int MAX_SNOOZES_PER_DAY = 2;

    private final SharedPreferences prefs;

    public PromptStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ── 生活リズムの写し ──

    public void saveRoutines(Routines routines) {
        SharedPreferences.Editor editor = prefs.edit();
        for (CareType type : CareType.values()) {
            List<RoutineSchedule> slots = routines.slotsOf(type);
            editor.putInt(KEY_SLOT_COUNT + type.getId(), slots.size());
            for (RoutineSchedule slot : slots) {
                editor.putString(KEY_TIME + slot.slotKey(), slot.expectedTimeText());
                editor.putBoolean(KEY_PROMPT + slot.slotKey(), slot.isPromptEnabled());
            }
            // 減った枠の残りを消す（古いアラームの登録解除は PetPromptScheduler.scheduleAll が行う）
            for (int i = slots.size(); i < SlotKey.MAX_SLOTS; i++) {
                editor.remove(KEY_TIME + SlotKey.of(type, i));
                editor.remove(KEY_PROMPT + SlotKey.of(type, i));
            }
        }
        editor.apply();
    }

    /** 保存が無い種別は既定値。 */
    public Routines loadRoutines() {
        Map<CareType, List<RoutineSchedule>> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            RoutineSchedule def = RoutineSchedule.defaultFor(type);
            int count = Math.max(1, Math.min(SlotKey.maxSlotsFor(type),
                    prefs.getInt(KEY_SLOT_COUNT + type.getId(), 1)));
            List<RoutineSchedule> slots = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String key = SlotKey.of(type, i);
                LocalTime time = RoutineSchedule.parseTime(prefs.getString(KEY_TIME + key, null));
                if (time == null && i > 0) {
                    continue;
                }
                boolean prompt = prefs.getBoolean(KEY_PROMPT + key, def.isPromptEnabled());
                slots.add(new RoutineSchedule(type, slots.size(), time == null ? def.getExpectedTime() : time,
                        def.getGraceMinutes(), def.isEnabled(), prompt));
            }
            map.put(type, slots);
        }
        return Routines.of(map);
    }

    // ── 今日の記録の写し ──

    /** @param slotKeys 当日に記録した枠の識別子 */
    public void saveRecordedToday(Set<String> slotKeys) {
        StringBuilder csv = new StringBuilder();
        for (String key : slotKeys) {
            if (SlotKey.parse(key) == null) {
                continue;
            }
            if (csv.length() > 0) {
                csv.append(',');
            }
            csv.append(key);
        }
        prefs.edit()
                .putString(KEY_RECORDED_DATE, LocalDate.now().toString())
                .putString(KEY_RECORDED_TYPES, csv.toString())
                .apply();
    }

    public void addRecordedToday(String slotKey) {
        Set<String> keys = recordedToday();
        keys.add(slotKey);
        saveRecordedToday(keys);
    }

    public Set<String> recordedToday() {
        Set<String> keys = new HashSet<>();
        if (!LocalDate.now().toString().equals(prefs.getString(KEY_RECORDED_DATE, ""))) {
            return keys;
        }
        for (String key : prefs.getString(KEY_RECORDED_TYPES, "").split(",")) {
            if (SlotKey.parse(key) != null) {
                keys.add(key);
            }
        }
        return keys;
    }

    /** 今日この枠を通知すべきか。記録済み、または「おやすみ」記録後は出さない。 */
    public boolean shouldPromptToday(String slotKey) {
        Set<String> recorded = recordedToday();
        return !recorded.contains(slotKey) && !PetStateCalculator.recordedType(recorded, CareType.SLEEP);
    }

    // ── 通知の許可を説明付きで求めたか（1 回だけ） ──

    public boolean notificationAsked() {
        return prefs.getBoolean(KEY_NOTIFICATION_ASKED, false);
    }

    public void markNotificationAsked() {
        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply();
    }

    // ── 「あとで」の回数 ──

    public int snoozeCount(String slotKey) {
        return prefs.getInt(snoozeKey(slotKey), 0);
    }

    public void incrementSnooze(String slotKey) {
        prefs.edit().putInt(snoozeKey(slotKey), snoozeCount(slotKey) + 1).apply();
    }

    private static String snoozeKey(String slotKey) {
        return KEY_SNOOZE + slotKey + "_" + LocalDate.now();
    }
}
