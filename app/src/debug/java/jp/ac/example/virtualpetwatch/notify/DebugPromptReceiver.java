package jp.ac.example.virtualpetwatch.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * デバッグビルド限定。adb から予定時刻を待たずにおねがい通知を出す。
 *
 * <pre>
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPromptReceiver --es type meal
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPromptReceiver --es slot meal_1
 * </pre>
 * 本番の {@link PetPromptReceiver} と同じ経路（記録済みなら出さない、表示後に翌日分を登録）を通る。
 */
public class DebugPromptReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Intent forwarded = new Intent(context, PetPromptReceiver.class)
                .setAction(PetPromptReceiver.ACTION_PROMPT)
                .putExtra(PetPromptReceiver.EXTRA_TYPE, intent.getStringExtra(PetPromptReceiver.EXTRA_TYPE))
                .putExtra(PetPromptReceiver.EXTRA_SLOT, intent.getStringExtra(PetPromptReceiver.EXTRA_SLOT));
        // システムに配送させる（goAsync が使える本番と同じ経路にする）
        context.sendBroadcast(forwarded);
    }
}
