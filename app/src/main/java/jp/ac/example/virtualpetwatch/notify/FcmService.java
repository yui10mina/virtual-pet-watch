package jp.ac.example.virtualpetwatch.notify;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.VirtualPetApp;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.ui.common.MainActivity;

/**
 * 家族端末での確認通知の受信（FCM）。
 *
 * サーバー（checkRoutines）が家族の端末トークンへ data-only で送る（title / message / dedupeKey）。
 * data-only なのでアプリが背面でもここが呼ばれ、通知の見た目とタップ遷移をアプリ側で決められる。
 * 通知本文は柔らかい事実の一文で、健康・安否の語は含まない。タップで家族ホームを開く。
 */
public class FcmService extends FirebaseMessagingService {

    private static final int REQUEST_OPEN = 5000;
    private static final String TAG = "FcmService";

    @Override
    public void onNewToken(@NonNull String token) {
        DeviceRepository repository = DeviceRepository.create(this);
        if (repository == null) {
            return;
        }
        repository.updateToken(token)
                .addOnFailureListener(error -> Log.w(TAG, "FCM トークンを保存できませんでした", error));
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Map<String, String> data = message.getData();
        // 旧形式（notification ブロック付き）も念のため読む
        RemoteMessage.Notification n = message.getNotification();
        String title = data.get("title");
        if (title == null) {
            title = n != null && n.getTitle() != null ? n.getTitle() : getString(R.string.family_home_title);
        }
        String body = data.get("message");
        if (body == null && n != null) {
            body = n.getBody();
        }
        if (body == null) {
            return;
        }

        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent openIntent = PendingIntent.getActivity(this, REQUEST_OPEN, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String dedupeKey = data.get("dedupeKey");
        int id = dedupeKey == null ? (int) (System.currentTimeMillis() & 0x7fffffff) : dedupeKey.hashCode();
        NotificationManagerCompat.from(this).notify(id,
                new NotificationCompat.Builder(this, VirtualPetApp.CHANNEL_FAMILY_NOTICE)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                        .setContentIntent(openIntent)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                        .setAutoCancel(true)
                        .build());
    }
}
