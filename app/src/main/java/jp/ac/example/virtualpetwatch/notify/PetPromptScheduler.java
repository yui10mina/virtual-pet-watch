package jp.ac.example.virtualpetwatch.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;

/**
 * 生活リズムの予定時刻に「おねがい」を出すためのアラーム登録。
 *
 * 分単位の正確さは不要なので {@code setAndAllowWhileIdle}（正確なアラーム権限なし）を使う。
 * 種別ごとに 1 本のアラームを持ち、再登録は上書きになる。
 */
public final class PetPromptScheduler {

    private static final int REQUEST_BASE_ALARM = 1000;
    /** 「あとで」の待ち時間 */
    public static final long SNOOZE_MINUTES = 30;

    private final Context context;
    private final AlarmManager alarmManager;
    private final PromptStore store;

    public PetPromptScheduler(Context context) {
        this.context = context.getApplicationContext();
        this.alarmManager = this.context.getSystemService(AlarmManager.class);
        this.store = new PromptStore(this.context);
    }

    /** 保存されている生活リズムで全種別を登録し直す（起動時・設定変更時・再起動後）。 */
    public void scheduleAll() {
        Map<CareType, RoutineSchedule> routines = store.loadRoutines();
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<CareType, RoutineSchedule> e : routines.entrySet()) {
            if (e.getValue().isPromptEnabled()) {
                scheduleAt(e.getKey(), e.getValue().nextPromptAt(now));
            } else {
                cancel(e.getKey());
            }
        }
    }

    /** この種別の次回（翌日以降の予定時刻）を登録する。 */
    public void scheduleNext(CareType type) {
        RoutineSchedule schedule = store.loadRoutines().get(type);
        if (schedule == null || !schedule.isPromptEnabled()) {
            cancel(type);
            return;
        }
        // 「今日の予定時刻」は既に過ぎているので nextPromptAt は翌日を返す
        scheduleAt(type, schedule.nextPromptAt(LocalDateTime.now()));
    }

    /** 「あとで」: 指定分後にもう一度。 */
    public void scheduleSnooze(CareType type, long minutes) {
        scheduleAt(type, LocalDateTime.now().plusMinutes(minutes));
    }

    public void scheduleAt(CareType type, LocalDateTime when) {
        if (alarmManager == null) {
            return;
        }
        long millis = when.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(type));
    }

    public void cancel(CareType type) {
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent(type));
        }
    }

    private PendingIntent pendingIntent(CareType type) {
        Intent intent = new Intent(context, PetPromptReceiver.class)
                .setAction(PetPromptReceiver.ACTION_PROMPT)
                .putExtra(PetPromptReceiver.EXTRA_TYPE, type.getId());
        return PendingIntent.getBroadcast(context, REQUEST_BASE_ALARM + type.ordinal(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
