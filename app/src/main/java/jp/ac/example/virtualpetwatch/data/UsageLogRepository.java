package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 評価ログ（groups/{g}/usage/{localDate}_{uid}）。
 *
 * evaluation.md §3 の「起動継続率」「家族タイムライン閲覧数」「催促反応率」を出すための
 * 日次カウンタで、{@code FieldValue.increment} で加算するだけ。個人を特定する情報や
 * 画面の内容は書かない。アプリは読まない（Admin のエクスポートだけが読む）。
 * オフライン中は Firestore が後で送る。
 */
public final class UsageLogRepository {

    private final FirebaseFirestore firestore;
    private final String uid;

    private UsageLogRepository(FirebaseFirestore firestore, String uid) {
        this.firestore = firestore;
        this.uid = uid;
    }

    public static UsageLogRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return null;
        }
        return new UsageLogRepository(FirebaseFirestore.getInstance(), user.getUid());
    }

    public String getUid() {
        return uid;
    }

    /** アプリ（本人画面・家族ホーム）を前面に出した回数 */
    public Task<Void> appOpened(String groupId) {
        return increment(groupId, USAGE_APP_OPENS);
    }

    /** 家族が当日のタイムラインを表示した回数 */
    public Task<Void> timelineViewed(String groupId) {
        return increment(groupId, USAGE_TIMELINE_VIEWS);
    }

    /** ペットのおねがい通知を表示した回数 */
    public Task<Void> promptShown(String groupId) {
        return increment(groupId, USAGE_PROMPTS_SHOWN);
    }

    /** おねがい通知の「できたよ」を押した回数 */
    public Task<Void> promptTapped(String groupId) {
        return increment(groupId, USAGE_PROMPTS_TAPPED);
    }

    private Task<Void> increment(String groupId, String field) {
        String localDate = LocalDate.now().toString();
        Map<String, Object> data = new HashMap<>();
        data.put(USAGE_UID, uid);
        data.put(USAGE_LOCAL_DATE, localDate);
        data.put(field, FieldValue.increment(1));
        data.put(USAGE_UPDATED_AT, FieldValue.serverTimestamp());
        return firestore.collection(COL_GROUPS).document(groupId)
                .collection(COL_USAGE).document(localDate + "_" + uid)
                .set(data, SetOptions.merge());
    }
}
