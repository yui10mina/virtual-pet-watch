package jp.ac.example.virtualpetwatch;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;

/** 起動時の共通初期化。通知チャネルはここで 1 回だけ作る。 */
public class VirtualPetApp extends Application {

    /** ペットのおねがい通知（本人向け） */
    public static final String CHANNEL_PET_PROMPT = "pet_prompt";
    /** 家族向けの確認通知 */
    public static final String CHANNEL_FAMILY_NOTICE = "family_notice";

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_PET_PROMPT,
                getString(R.string.channel_pet_prompt_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(getString(R.string.channel_pet_prompt_description));
        manager.createNotificationChannel(channel);

        NotificationChannel family = new NotificationChannel(
                CHANNEL_FAMILY_NOTICE,
                getString(R.string.channel_family_notice_name),
                NotificationManager.IMPORTANCE_HIGH);
        family.setDescription(getString(R.string.channel_family_notice_description));
        manager.createNotificationChannel(family);
    }
}
