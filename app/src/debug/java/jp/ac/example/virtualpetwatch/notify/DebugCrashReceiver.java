package jp.ac.example.virtualpetwatch.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * デバッグビルド限定。Crashlytics にレポートが届くことを確認するために意図的に落とす。
 *
 * <pre>
 *   adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugCrashReceiver
 * </pre>
 * レポートは次回起動時に送られる。
 */
public class DebugCrashReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        throw new IllegalStateException("Crashlytics 到達確認用のテストクラッシュ");
    }
}
