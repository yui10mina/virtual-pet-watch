package jp.ac.example.virtualpetwatch.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import jp.ac.example.virtualpetwatch.ui.elder.PetActivity;

/**
 * デバッグビルド限定。時刻を固定して本人画面を開き、部屋の朝・昼・夕・夜の見え方を確かめる。
 *
 * <pre>
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugSceneReceiver --es time 07:30
 * </pre>
 * 記録の状態は本物のまま。時刻だけが固定される（ふつうに開き直すと戻る）。
 */
public class DebugSceneReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent open = new Intent(context, PetActivity.class)
                .putExtra(PetActivity.EXTRA_DEBUG_TIME, intent.getStringExtra("time"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(open);
    }
}
