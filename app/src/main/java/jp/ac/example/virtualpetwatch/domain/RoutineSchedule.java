package jp.ac.example.virtualpetwatch.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 生活リズムの時刻の枠 1 つ（起床 7:30、昼ごはん 12:00 など）。
 * Firestore の routines/{type}.slots[index] に対応する値オブジェクト。
 *
 * 「予定時刻＋許容遅延を過ぎても記録が無い」が確認通知の条件になる。
 * ここでは時刻の計算だけを行い、通知の判定自体は Cloud Functions 側にも同じ規則で置く。
 */
public final class RoutineSchedule {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    public static final int MIN_GRACE_MINUTES = 0;
    public static final int MAX_GRACE_MINUTES = 240;

    private final SlotKey key;
    private final LocalTime expectedTime;
    private final int graceMinutes;
    private final boolean enabled;
    private final boolean promptEnabled;

    /** 先頭の枠（index 0）。 */
    public RoutineSchedule(CareType type, LocalTime expectedTime, int graceMinutes,
                           boolean enabled, boolean promptEnabled) {
        this(type, 0, expectedTime, graceMinutes, enabled, promptEnabled);
    }

    public RoutineSchedule(CareType type, int index, LocalTime expectedTime, int graceMinutes,
                           boolean enabled, boolean promptEnabled) {
        if (type == null || expectedTime == null) {
            throw new IllegalArgumentException("type と expectedTime は必須です");
        }
        if (graceMinutes < MIN_GRACE_MINUTES || graceMinutes > MAX_GRACE_MINUTES) {
            throw new IllegalArgumentException("graceMinutes は 0〜240 の範囲で指定してください");
        }
        this.key = new SlotKey(type, index);
        this.expectedTime = expectedTime;
        this.graceMinutes = graceMinutes;
        this.enabled = enabled;
        this.promptEnabled = promptEnabled;
    }

    /**
     * 既定の枠の並び。ごはんだけ朝・昼・晩の 3 枠（08:00 / 12:00 / 18:00。確認のお知らせは朝だけ、
     * ペットのおねがいは 3 回とも）。ほかは 1 枠。functions/src/domain/summary.ts の DEFAULT_ROUTINES と同じ値。
     * 家族が設定しなくても、本人はごはんを 1 日 3 回記録できる（班の要望 2026-10-21）。
     */
    public static List<RoutineSchedule> defaultsFor(CareType type) {
        if (type == CareType.MEAL) {
            return Collections.unmodifiableList(Arrays.asList(
                    new RoutineSchedule(type, 0, LocalTime.of(8, 0), 120, true, true),
                    new RoutineSchedule(type, 1, LocalTime.of(12, 0), 120, false, true),
                    new RoutineSchedule(type, 2, LocalTime.of(18, 0), 120, false, true)));
        }
        return Collections.singletonList(defaultFor(type));
    }

    /**
     * 既定値の先頭の枠: 起床 07:30/90 分、ごはん 08:00/120 分、おさんぽ 15:00/180 分、
     * おやすみ 21:30/判定なし、おくすり 08:30/120 分（家族が使うと決めるまで判定もお願いもなし）。
     * 枠の並び全体は {@link #defaultsFor}。
     */
    public static RoutineSchedule defaultFor(CareType type) {
        switch (type) {
            case WAKE:
                return new RoutineSchedule(type, LocalTime.of(7, 30), 90, true, true);
            case MEAL:
                return new RoutineSchedule(type, LocalTime.of(8, 0), 120, true, true);
            case WALK:
                return new RoutineSchedule(type, LocalTime.of(15, 0), 180, true, true);
            case MEDICINE:
                return new RoutineSchedule(type, LocalTime.of(8, 30), 120, false, false);
            case SLEEP:
            default:
                return new RoutineSchedule(type, LocalTime.of(21, 30), 0, false, false);
        }
    }

    /** 添字だけを変えた写し（枠の並べ替え・削除のあとに使う）。 */
    public RoutineSchedule withIndex(int index) {
        return new RoutineSchedule(key.getType(), index, expectedTime, graceMinutes, enabled, promptEnabled);
    }

    public CareType getType() {
        return key.getType();
    }

    public int getIndex() {
        return key.getIndex();
    }

    public SlotKey getKey() {
        return key;
    }

    /** 枠の識別子（"meal", "meal_1" …）。careEvents.routineId / routineStatus のキー */
    public String slotKey() {
        return key.toString();
    }

    public LocalTime getExpectedTime() {
        return expectedTime;
    }

    public int getGraceMinutes() {
        return graceMinutes;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isPromptEnabled() {
        return promptEnabled;
    }

    /** 予定時刻＋許容遅延。これを過ぎて記録が無ければ「未確認」。 */
    public LocalTime deadline() {
        return expectedTime.plusMinutes(graceMinutes);
    }

    /**
     * 有効な予定で、期限を過ぎているか（当日内で判定。日跨ぎは扱わない）。
     *
     * <p>用途は端末内の見積もり（ペットの表示、おねがい通知の抑制）に限る。
     * 家族画面の「確認待ち」や確認通知の正式な判定は Cloud Functions が行い、
     * アプリは {@code dailySummaries} の結果を表示する（architecture-v2.md §7, §9）。
     * このメソッドの結果でサーバー判定を代替しないこと。
     */
    public boolean isOverdue(LocalTime now) {
        return enabled && now.isAfter(deadline());
    }

    /** 次におねがい通知を出す日時。今日の予定時刻がまだ先ならそれ、過ぎていれば明日。 */
    public LocalDateTime nextPromptAt(LocalDateTime now) {
        LocalDateTime today = LocalDateTime.of(now.toLocalDate(), expectedTime);
        if (today.isAfter(now)) {
            return today;
        }
        return LocalDateTime.of(now.toLocalDate().plusDays(1), expectedTime);
    }

    /** "07:30" 形式の文字列。Firestore に保存する表現。 */
    public String expectedTimeText() {
        return expectedTime.format(TIME_FORMAT);
    }

    /** "07:30" 形式を LocalTime にする。不正なら null。 */
    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text.trim(), TIME_FORMAT);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * 当日の期限を日時にする。Functions 側 {@code evaluateSlot} と同じ計算。
     * {@link #isOverdue(LocalTime)} と同様、端末内の見積もり用で、正式な確認判定には使わない。
     */
    public LocalDateTime deadlineOn(LocalDate date) {
        return LocalDateTime.of(date, expectedTime).plusMinutes(graceMinutes);
    }
}
