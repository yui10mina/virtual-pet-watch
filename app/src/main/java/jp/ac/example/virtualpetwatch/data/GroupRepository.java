package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 家族グループとユーザープロフィールの読み書き。
 *
 * 決定 D3 により、高齢者本人の Firebase UID がそのままグループ ID になる
 * （1 グループ＝高齢者 1 人＋家族 N 人）。
 */
public final class GroupRepository {

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;

    private GroupRepository(FirebaseFirestore firestore, FirebaseUser user) {
        this.firestore = firestore;
        this.user = user;
    }

    public static GroupRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return null;
        }
        return new GroupRepository(FirebaseFirestore.getInstance(), currentUser);
    }

    /** ログイン中ユーザーの UID（＝高齢者として使う場合のグループ ID）。 */
    public String getUid() {
        return user.getUid();
    }

    public DocumentReference groupRef(String groupId) {
        return firestore.collection(COL_GROUPS).document(groupId);
    }

    public DocumentReference memberRef(String groupId, String uid) {
        return groupRef(groupId).collection(COL_MEMBERS).document(uid);
    }

    public DocumentReference profileRef(String uid) {
        return firestore.collection(COL_USERS).document(uid);
    }

    /**
     * 本人を elder 兼管理者とする個人グループが無ければ作成する。
     * groups / members / users を 1 バッチで書く（firestore.rules の初回作成条件に対応）。
     *
     * <p>users/{uid} が既に family として登録されている場合は何も書かず
     * {@link RoleConflictException} で失敗する。ルール側でも role は不変だが、
     * 誤操作で家族の所属を壊さないようクライアントでも先に止める。
     */
    public Task<Void> ensurePersonalGroup() {
        String groupId = user.getUid();
        DocumentReference groupRef = groupRef(groupId);
        DocumentReference memberRef = memberRef(groupId, user.getUid());
        DocumentReference profileRef = profileRef(user.getUid());

        return profileRef.get().continueWithTask(profileTask -> {
            if (!profileTask.isSuccessful()) {
                Exception exception = profileTask.getException();
                return Tasks.forException(exception == null
                        ? new IllegalStateException("ユーザー情報を確認できませんでした。")
                        : exception);
            }
            DocumentSnapshot profile = profileTask.getResult();
            if (profile.exists() && !ROLE_ELDER.equals(profile.getString(USER_ROLE))) {
                return Tasks.forException(new RoleConflictException(profile.getString(USER_ROLE)));
            }
            return groupRef.get();
        }).continueWithTask(groupTask -> {
            if (!groupTask.isSuccessful()) {
                Exception exception = groupTask.getException();
                return Tasks.forException(exception == null
                        ? new IllegalStateException("個人グループを確認できませんでした。")
                        : exception);
            }
            if (groupTask.getResult().exists()) {
                return Tasks.forResult(null);
            }

            Map<String, Object> group = new HashMap<>();
            group.put(GROUP_NAME, "個人用グループ");
            group.put(GROUP_TIMEZONE, TimeZone.getDefault().getID());
            group.put(GROUP_CREATED_AT, FieldValue.serverTimestamp());

            Map<String, Object> member = new HashMap<>();
            member.put(MEMBER_ROLE, ROLE_ELDER);
            member.put(MEMBER_IS_ADMIN, true);
            member.put(MEMBER_DISPLAY_NAME, "利用者");
            member.put(MEMBER_JOINED_AT, FieldValue.serverTimestamp());

            Map<String, Object> profileData = new HashMap<>();
            profileData.put(USER_ROLE, ROLE_ELDER);
            profileData.put(USER_GROUP_ID, groupId);
            profileData.put(USER_UPDATED_AT, FieldValue.serverTimestamp());

            WriteBatch batch = firestore.batch();
            batch.set(groupRef, group);
            batch.set(memberRef, member);
            batch.set(profileRef, profileData);
            return batch.commit();
        });
    }

    /**
     * 個人グループの timezone を、いまの本人端末のタイムゾーンに合わせる（違うときだけ書く）。
     *
     * サーバーの確認判定（予定時刻・通知の時間帯・「今日」の区切り）はグループの timezone で行う。
     * 本人の端末は自分のタイムゾーンで記録するので、両者がずれると判定が数時間ずれる。
     * 作成時の値のまま固定せず、本人画面を開くたびに確かめる（本人＝管理者だけが更新できる）。
     */
    public Task<Void> syncPersonalGroupTimezone() {
        DocumentReference groupRef = groupRef(user.getUid());
        String deviceZone = TimeZone.getDefault().getID();
        return groupRef.get().continueWithTask(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                return Tasks.forResult(null);
            }
            if (deviceZone.equals(task.getResult().getString(GROUP_TIMEZONE))) {
                return Tasks.forResult(null);
            }
            Map<String, Object> update = new HashMap<>();
            update.put(GROUP_TIMEZONE, deviceZone);
            update.put(GROUP_UPDATED_AT, FieldValue.serverTimestamp());
            return groupRef.update(update);
        });
    }

    /** 既に別の役割（family）で登録済みのユーザーが本人として登録しようとした。 */
    public static final class RoleConflictException extends IllegalStateException {
        private final String existingRole;

        RoleConflictException(String existingRole) {
            super("このアカウントは既に " + existingRole + " として登録されています。");
            this.existingRole = existingRole;
        }

        public String getExistingRole() {
            return existingRole;
        }
    }

    /** users/{uid} から役割とグループを読む。未登録なら null。 */
    public Task<Membership> loadMembership() {
        return profileRef(user.getUid()).get().continueWith(task -> {
            if (!task.isSuccessful()) {
                Exception exception = task.getException();
                throw exception == null
                        ? new IllegalStateException("ユーザー情報を取得できませんでした。")
                        : exception;
            }
            return toMembership(task.getResult());
        });
    }

    /**
     * 起動時の振り分け用。端末の控えに役割があればそれを返し、サーバーの返事を待たない。
     *
     * 役割とグループは登録したあと変わらないので、控えで画面を決めてよい
     * （開いた先の画面は、これまでどおりサーバーと同期する）。
     * 控えが無い・役割が入っていないとき（初回のログイン直後など）だけ {@link #loadMembership} で読む。
     */
    public Task<Membership> loadMembershipCacheFirst() {
        return profileRef(user.getUid()).get(Source.CACHE).continueWithTask(task -> {
            Membership cached = task.isSuccessful() ? toMembership(task.getResult()) : null;
            if (cached != null && cached.getRole() != null) {
                return Tasks.forResult(cached);
            }
            return loadMembership();
        });
    }

    private static Membership toMembership(DocumentSnapshot profile) {
        if (profile == null || !profile.exists()) {
            return null;
        }
        return new Membership(profile.getString(USER_ROLE), profile.getString(USER_GROUP_ID));
    }

    /** ログイン中ユーザーの役割と所属グループ。 */
    public static final class Membership {
        private final String role;
        private final String groupId;

        Membership(String role, String groupId) {
            this.role = role;
            this.groupId = groupId;
        }

        public String getRole() {
            return role;
        }

        public String getGroupId() {
            return groupId;
        }

        public boolean isFamily() {
            return ROLE_FAMILY.equals(role);
        }

        public boolean isElder() {
            return ROLE_ELDER.equals(role);
        }
    }
}
