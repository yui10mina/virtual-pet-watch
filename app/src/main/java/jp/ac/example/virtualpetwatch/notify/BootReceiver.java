package jp.ac.example.virtualpetwatch.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 端末の再起動でアラームは消えるので、保存済みの生活リズムから登録し直す。 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            new PetPromptScheduler(context).scheduleAll();
        }
    }
}
