package jp.ac.example.virtualpetwatch.notify;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationManagerCompat;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;

/**
 * おねがい通知のアクション。
 *
 * 「できたよ」→ {@code triggerSource=pet_prompt} で記録する（A-08）。
 * 「あとで」→ 30 分後にもう一度（1 日 2 回まで）。
 */
public class PetPromptActionReceiver extends BroadcastReceiver {

    public static final String ACTION_DONE = "jp.ac.example.virtualpetwatch.PET_PROMPT_DONE";
    public static final String ACTION_LATER = "jp.ac.example.virtualpetwatch.PET_PROMPT_LATER";
    private static final int REQUEST_BASE_DONE = 2000;
    private static final int REQUEST_BASE_LATER = 3000;
    private static final String TAG = "PetPromptAction";
    /** goAsync の猶予は約 10 秒。オフラインで Task が完了しない場合もここで受信処理を終える */
    private static final long ASYNC_LIMIT_MS = 8_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        CareType type = CareType.fromId(intent.getStringExtra(PetPromptReceiver.EXTRA_TYPE));
        if (type == null) {
            return;
        }
        NotificationManagerCompat.from(context).cancel(PetPromptReceiver.notificationId(type));
        PromptStore store = new PromptStore(context);

        if (ACTION_DONE.equals(intent.getAction())) {
            store.addRecordedToday(type);
            CareEventRepository repository = CareEventRepository.create(context);
            if (repository == null) {
                Log.w(TAG, "できたよ: 未ログインのため記録できません");
                return;
            }
            UsageLogRepository usage = UsageLogRepository.create(context);
            if (usage != null) {
                usage.promptTapped(repository.getGroupId());
            }
            // アラームからの起動ではプロセスが新規生成されることがある。
            // 書込がローカル永続化に届く前に回収されないよう、完了（または上限時間）まで受信を延ばす。
            final PendingResult pending = goAsync();
            final Handler handler = new Handler(Looper.getMainLooper());
            final boolean[] finished = {false};
            Runnable finish = () -> {
                if (!finished[0]) {
                    finished[0] = true;
                    pending.finish();
                }
            };
            repository.saveCareEvent(type, context.getString(labelFor(type)),
                            FirestoreFields.TRIGGER_PET_PROMPT)
                    .addOnCompleteListener(task -> {
                        if (!task.isSuccessful()) {
                            Log.w(TAG, "できたよ: 記録の保存に失敗しました", task.getException());
                        }
                        finish.run();
                    });
            handler.postDelayed(finish, ASYNC_LIMIT_MS);
        } else if (ACTION_LATER.equals(intent.getAction())) {
            if (store.snoozeCount(type) < PromptStore.MAX_SNOOZES_PER_DAY) {
                store.incrementSnooze(type);
                new PetPromptScheduler(context).scheduleSnooze(type, PetPromptScheduler.SNOOZE_MINUTES);
            }
        }
    }

    static PendingIntent pendingIntent(Context context, String action, CareType type) {
        Intent intent = new Intent(context, PetPromptActionReceiver.class)
                .setAction(action)
                .putExtra(PetPromptReceiver.EXTRA_TYPE, type.getId());
        int base = ACTION_DONE.equals(action) ? REQUEST_BASE_DONE : REQUEST_BASE_LATER;
        return PendingIntent.getBroadcast(context, base + type.ordinal(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int labelFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.care_wake;
            case MEAL:
                return R.string.care_meal;
            case WALK:
                return R.string.care_walk;
            case SLEEP:
            default:
                return R.string.care_sleep;
        }
    }
}
