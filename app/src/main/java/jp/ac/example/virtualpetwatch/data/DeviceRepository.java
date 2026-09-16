package jp.ac.example.virtualpetwatch.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 端末ごとのハートビート（devices/{uid}_{installId}）。
 *
 * 高齢者端末は起動時と記録時に {@code lastSeenAt} を更新する。Cloud Functions は
 * これが一定時間より古いときだけ「未同期」と判定し、通信の遅れを健康上の異常と
 * 混同しないようにする（architecture-v2.md §9）。FCM トークンも同じ場所に置く（F-06）。
 */
public final class DeviceRepository {

    private static final String PREFS = "device";
    private static final String KEY_INSTALL_ID = "installId";

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;
    private final String installId;
    private final String appVersion;

    private DeviceRepository(FirebaseFirestore firestore, FirebaseUser user, String installId, String appVersion) {
        this.firestore = firestore;
        this.user = user;
        this.installId = installId;
        this.appVersion = appVersion;
    }

    public static DeviceRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return null;
        }
        return new DeviceRepository(FirebaseFirestore.getInstance(), currentUser, installId(context), appVersion(context));
    }

    /** アプリのインストールごとに 1 つの ID。再インストールで変わる。 */
    public static String installId(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = prefs.getString(KEY_INSTALL_ID, null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString(KEY_INSTALL_ID, id).apply();
        }
        return id;
    }

    private static String appVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "unknown";
        }
    }

    public String deviceId() {
        return user.getUid() + "_" + installId;
    }

    /**
     * FCM トークンを保存する（家族端末の確認通知の宛先）。
     *
     * ルール上 devices の書込には groupId / role / platform が必要なので、端末ドキュメントは
     * {@link #touch} が先に作る。まだ無いとき（トークンの発行がハートビートより先だったとき）は
     * 何もしない。次にホーム画面を開いたときの heartbeat が touch → updateToken の順で登録する。
     */
    public Task<Void> updateToken(String token) {
        DocumentReference ref = firestore.collection(COL_DEVICES).document(deviceId());
        return ref.get().continueWithTask(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                return Tasks.forResult(null);
            }
            Map<String, Object> data = new HashMap<>();
            data.put(DEVICE_UID, user.getUid());
            data.put(DEVICE_FCM_TOKEN, token);
            data.put(DEVICE_UPDATED_AT, FieldValue.serverTimestamp());
            return ref.set(data, SetOptions.merge());
        });
    }

    /** lastSeenAt を今にする。オフラインなら Firestore が後で送る。 */
    public Task<Void> touch(String groupId, String role) {
        Map<String, Object> data = new HashMap<>();
        data.put(DEVICE_UID, user.getUid());
        data.put(DEVICE_GROUP_ID, groupId);
        data.put(DEVICE_ROLE, role);
        data.put(DEVICE_PLATFORM, PLATFORM_ANDROID);
        data.put(DEVICE_APP_VERSION, appVersion);
        data.put(DEVICE_LAST_SEEN_AT, FieldValue.serverTimestamp());
        data.put(DEVICE_UPDATED_AT, FieldValue.serverTimestamp());
        return firestore.collection(COL_DEVICES).document(deviceId()).set(data, SetOptions.merge());
    }
}
