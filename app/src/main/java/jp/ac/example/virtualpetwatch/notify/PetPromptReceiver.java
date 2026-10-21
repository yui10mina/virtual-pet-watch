package jp.ac.example.virtualpetwatch.notify;

import android.Manifest;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.VirtualPetApp;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.SlotKey;
import jp.ac.example.virtualpetwatch.ui.common.MainActivity;

/**
 * 予定時刻のアラームを受け取り、ペットの一人称で「おねがい」を通知する。
 *
 * 今日すでに記録済みの枠や「おやすみ」記録後は出さない。表示後は翌日分を登録する。
 * 文言は義務ではなくお願いにし、健康や安否の語は使わない。
 */
public class PetPromptReceiver extends BroadcastReceiver {

    public static final String ACTION_PROMPT = "jp.ac.example.virtualpetwatch.PET_PROMPT";
    /** 種別 ID（1 枠だけだった頃のアラームとの互換のため残す） */
    public static final String EXTRA_TYPE = "type";
    /** 時刻の枠の識別子（"meal", "meal_1" …）。無ければ種別の先頭の枠 */
    public static final String EXTRA_SLOT = "slot";
    private static final int REQUEST_BASE_OPEN = 4000;
    private static final int NOTIFICATION_BASE = 100;
    private static final String TAG = "PetPrompt";
    /** goAsync の猶予は約 10 秒。評価ログの書込がローカル永続化に届くまで受信処理を延ばす上限 */
    private static final long ASYNC_LIMIT_MS = 8_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        SlotKey key = slotKeyOf(intent);
        if (key == null) {
            return;
        }
        PromptStore store = new PromptStore(context);
        PetPromptScheduler scheduler = new PetPromptScheduler(context);

        if (store.shouldPromptToday(key.toString())) {
            show(context, key);
            logShown(context);
        }
        scheduler.scheduleNext(key.toString());
    }

    /** Intent から枠を読む。slot が無ければ type の先頭の枠。 */
    static SlotKey slotKeyOf(Intent intent) {
        SlotKey key = SlotKey.parse(intent.getStringExtra(EXTRA_SLOT));
        if (key != null) {
            return key;
        }
        CareType type = CareType.fromId(intent.getStringExtra(EXTRA_TYPE));
        return type == null ? null : new SlotKey(type, 0);
    }

    /** request code / 通知 ID の枠ごとの固定の差分（種別 × 枠数 + 添字）。 */
    static int offsetOf(SlotKey key) {
        return key.getType().ordinal() * SlotKey.MAX_SLOTS + key.getIndex();
    }

    /**
     * 評価ログ（表示回数）。本人の uid がグループ ID（D3）。
     * アラーム起動ではプロセスが直後に回収されるので、PetPromptActionReceiver と同じく
     * goAsync で完了（または上限時間）まで延命する。書けなくても通知は出している。
     */
    private void logShown(Context context) {
        UsageLogRepository usage = UsageLogRepository.create(context);
        if (usage == null) {
            return;
        }
        final PendingResult pending = goAsync();
        if (pending == null) {
            // システム経由でない呼び出し（テストや直接呼び出し）では延命できない。書込だけ投げる
            usage.promptShown(usage.getUid())
                    .addOnFailureListener(e -> Log.w(TAG, "おねがい表示ログを保存できませんでした", e));
            return;
        }
        final boolean[] finished = {false};
        Runnable finish = () -> {
            if (!finished[0]) {
                finished[0] = true;
                pending.finish();
            }
        };
        usage.promptShown(usage.getUid()).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                Log.w(TAG, "おねがい表示ログを保存できませんでした", task.getException());
            }
            finish.run();
        });
        new Handler(Looper.getMainLooper()).postDelayed(finish, ASYNC_LIMIT_MS);
    }

    private void show(Context context, SlotKey key) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent openIntent = PendingIntent.getActivity(context, REQUEST_BASE_OPEN + offsetOf(key),
                open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, VirtualPetApp.CHANNEL_PET_PROMPT)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(context.getString(titleFor(key.getType())))
                .setContentText(context.getString(R.string.prompt_body))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(context.getString(R.string.prompt_body)))
                .setContentIntent(openIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.prompt_action_done),
                        PetPromptActionReceiver.pendingIntent(context, PetPromptActionReceiver.ACTION_DONE, key))
                .addAction(0, context.getString(R.string.prompt_action_later),
                        PetPromptActionReceiver.pendingIntent(context, PetPromptActionReceiver.ACTION_LATER, key))
                .build();

        NotificationManagerCompat.from(context).notify(notificationId(key), notification);
    }

    public static int notificationId(SlotKey key) {
        return NOTIFICATION_BASE + offsetOf(key);
    }

    static int titleFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.prompt_title_wake;
            case MEAL:
                return R.string.prompt_title_meal;
            case WALK:
                return R.string.prompt_title_walk;
            case MEDICINE:
                return R.string.prompt_title_medicine;
            case SLEEP:
            default:
                return R.string.prompt_title_sleep;
        }
    }
}
