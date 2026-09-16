package jp.ac.example.virtualpetwatch.notify;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;

/**
 * おねがい通知に必要な情報の端末内の写し。
 *
 * アプリが起動していないとき（アラーム受信時・再起動時）にも、生活リズムと
 * 「今日もう記録したか」を判断できるように SharedPreferences に持つ。
 * 正本は Firestore で、PetActivity が購読のたびに更新する。
 */
public final class PromptStore {

    private static final String PREFS = "prompts";
    private static final String KEY_TIME = "time_";
    private static final String KEY_PROMPT = "prompt_";
    private static final String KEY_RECORDED_DATE = "recorded_date";
    private static final String KEY_RECORDED_TYPES = "recorded_types";
    private static final String KEY_SNOOZE = "snooze_";
    private static final String KEY_NOTIFICATION_ASKED = "notification_asked";

    /** 「あとで」を押せる回数（1 日・種別ごと） */
    public static final int MAX_SNOOZES_PER_DAY = 2;

    private final SharedPreferences prefs;

    public PromptStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ── 生活リズムの写し ──

    public void saveRoutines(Map<CareType, RoutineSchedule> routines) {
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<CareType, RoutineSchedule> e : routines.entrySet()) {
            String id = e.getKey().getId();
            editor.putString(KEY_TIME + id, e.getValue().expectedTimeText());
            editor.putBoolean(KEY_PROMPT + id, e.getValue().isPromptEnabled());
        }
        editor.apply();
    }

    /** 保存が無い種別は既定値。 */
    public Map<CareType, RoutineSchedule> loadRoutines() {
        Map<CareType, RoutineSchedule> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            RoutineSchedule def = RoutineSchedule.defaultFor(type);
            LocalTime time = RoutineSchedule.parseTime(prefs.getString(KEY_TIME + type.getId(), null));
            boolean prompt = prefs.getBoolean(KEY_PROMPT + type.getId(), def.isPromptEnabled());
            map.put(type, new RoutineSchedule(type, time == null ? def.getExpectedTime() : time,
                    def.getGraceMinutes(), def.isEnabled(), prompt));
        }
        return map;
    }

    // ── 今日の記録の写し ──

    public void saveRecordedToday(Set<CareType> types) {
        StringBuilder csv = new StringBuilder();
        for (CareType type : types) {
            if (csv.length() > 0) {
                csv.append(',');
            }
            csv.append(type.getId());
        }
        prefs.edit()
                .putString(KEY_RECORDED_DATE, LocalDate.now().toString())
                .putString(KEY_RECORDED_TYPES, csv.toString())
                .apply();
    }

    public void addRecordedToday(CareType type) {
        Set<CareType> types = recordedToday();
        types.add(type);
        saveRecordedToday(types);
    }

    public Set<CareType> recordedToday() {
        Set<CareType> types = EnumSet.noneOf(CareType.class);
        if (!LocalDate.now().toString().equals(prefs.getString(KEY_RECORDED_DATE, ""))) {
            return types;
        }
        for (String id : prefs.getString(KEY_RECORDED_TYPES, "").split(",")) {
            CareType type = CareType.fromId(id);
            if (type != null) {
                types.add(type);
            }
        }
        return types;
    }

    /** 今日この種別を通知すべきか。記録済み、または「おやすみ」記録後は出さない。 */
    public boolean shouldPromptToday(CareType type) {
        Set<CareType> recorded = recordedToday();
        return !recorded.contains(type) && !recorded.contains(CareType.SLEEP);
    }

    // ── 通知の許可を説明付きで求めたか（1 回だけ） ──

    public boolean notificationAsked() {
        return prefs.getBoolean(KEY_NOTIFICATION_ASKED, false);
    }

    public void markNotificationAsked() {
        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply();
    }

    // ── 「あとで」の回数 ──

    public int snoozeCount(CareType type) {
        return prefs.getInt(snoozeKey(type), 0);
    }

    public void incrementSnooze(CareType type) {
        prefs.edit().putInt(snoozeKey(type), snoozeCount(type) + 1).apply();
    }

    private static String snoozeKey(CareType type) {
        return KEY_SNOOZE + type.getId() + "_" + LocalDate.now();
    }
}
