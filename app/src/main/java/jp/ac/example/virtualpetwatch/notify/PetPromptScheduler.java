package jp.ac.example.virtualpetwatch.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDateTime;
import java.time.ZoneId;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.domain.SlotKey;

/**
 * 生活リズムの予定時刻に「おねがい」を出すためのアラーム登録。
 *
 * 分単位の正確さは不要なので {@code setAndAllowWhileIdle}（正確なアラーム権限なし）を使う。
 * 時刻の枠ごとに 1 本のアラームを持ち（request code は枠ごとに固定）、再登録は上書きになる。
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

    /**
     * 保存されている生活リズムで全枠を登録し直す（起動時・設定変更時・再起動後）。
     * 設定に無くなった枠のアラームは解除する。
     */
    public void scheduleAll() {
        Routines routines = store.loadRoutines();
        LocalDateTime now = LocalDateTime.now();
        for (CareType type : CareType.values()) {
            int count = routines.slotsOf(type).size();
            for (RoutineSchedule slot : routines.slotsOf(type)) {
                if (slot.isPromptEnabled()) {
                    scheduleAt(slot.slotKey(), slot.nextPromptAt(now));
                } else {
                    cancel(slot.slotKey());
                }
            }
            for (int i = count; i < SlotKey.MAX_SLOTS; i++) {
                cancel(SlotKey.of(type, i));
            }
        }
    }

    /** この枠の次回（翌日以降の予定時刻）を登録する。 */
    public void scheduleNext(String slotKey) {
        RoutineSchedule slot = store.loadRoutines().find(slotKey);
        if (slot == null || !slot.isPromptEnabled()) {
            cancel(slotKey);
            return;
        }
        // 「今日の予定時刻」は既に過ぎているので nextPromptAt は翌日を返す
        scheduleAt(slotKey, slot.nextPromptAt(LocalDateTime.now()));
    }

    /** 「あとで」: 指定分後にもう一度。 */
    public void scheduleSnooze(String slotKey, long minutes) {
        scheduleAt(slotKey, LocalDateTime.now().plusMinutes(minutes));
    }

    public void scheduleAt(String slotKey, LocalDateTime when) {
        PendingIntent intent = pendingIntent(slotKey);
        if (alarmManager == null || intent == null) {
            return;
        }
        long millis = when.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent);
    }

    public void cancel(String slotKey) {
        PendingIntent intent = pendingIntent(slotKey);
        if (alarmManager != null && intent != null) {
            alarmManager.cancel(intent);
        }
    }

    private PendingIntent pendingIntent(String slotKey) {
        SlotKey key = SlotKey.parse(slotKey);
        if (key == null) {
            return null;
        }
        Intent intent = new Intent(context, PetPromptReceiver.class)
                .setAction(PetPromptReceiver.ACTION_PROMPT)
                .putExtra(PetPromptReceiver.EXTRA_TYPE, key.getType().getId())
                .putExtra(PetPromptReceiver.EXTRA_SLOT, key.toString());
        return PendingIntent.getBroadcast(context, REQUEST_BASE_ALARM + PetPromptReceiver.offsetOf(key), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
