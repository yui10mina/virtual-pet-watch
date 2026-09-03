package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 家族招待コードの発行と、コードによる参加。
 *
 * 招待は invites/{code} に保存し、参加時は members / users の作成と
 * 招待の claimed 化を 1 つのトランザクションで行う。
 */
public final class InviteRepository {

    private static final String INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int INVITE_LENGTH = 8;
    private static final long INVITE_VALID_DAYS = 7L;
    private static final int MAX_DISPLAY_NAME_LENGTH = 80;

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;
    private final GroupRepository groups;
    private final SecureRandom random = new SecureRandom();

    private InviteRepository(FirebaseFirestore firestore, FirebaseUser user, GroupRepository groups) {
        this.firestore = firestore;
        this.user = user;
        this.groups = groups;
    }

    public static InviteRepository create(Context context) {
        GroupRepository groups = GroupRepository.create(context);
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (groups == null || currentUser == null) {
            return null;
        }
        return new InviteRepository(FirebaseFirestore.getInstance(), currentUser, groups);
    }

    /** 7 日間有効・1 回限りの招待コードを発行する（発行者のグループ宛て）。 */
    public Task<String> createInvite() {
        return groups.ensurePersonalGroup().continueWithTask(setupTask -> {
            if (!setupTask.isSuccessful()) {
                Exception exception = setupTask.getException();
                return Tasks.forException(exception == null
                        ? new IllegalStateException("グループの準備に失敗しました。")
                        : exception);
            }
            return createInvite(user.getUid());
        });
    }

    /** 有効な招待コードで、ログイン中ユーザーを family として参加させる。 */
    public Task<String> claimInvite(String rawCode, String displayName) {
        String code = normalizeCode(rawCode);
        if (code.length() != INVITE_LENGTH) {
            return Tasks.forException(new IllegalArgumentException(
                    "招待コードは8文字で入力してください。"));
        }

        DocumentReference inviteRef = firestore.collection(COL_INVITES).document(code);
        final String finalDisplayName = sanitizeDisplayName(displayName);

        return inviteRef.get().continueWithTask(inviteTask -> {
            if (!inviteTask.isSuccessful()) {
                Exception exception = inviteTask.getException();
                return Tasks.forException(exception == null
                        ? new IllegalStateException("招待コードを確認できませんでした。")
                        : exception);
            }
            if (!isActiveInvite(inviteTask.getResult())) {
                return Tasks.forException(new IllegalArgumentException(
                        "招待コードが無効か、有効期限が切れています。"));
            }

            return firestore.runTransaction(transaction -> {
                DocumentSnapshot latestInvite = transaction.get(inviteRef);
                if (!isActiveInvite(latestInvite)) {
                    throw new IllegalArgumentException("招待コードが無効か、すでに使用されています。");
                }
                String groupId = latestInvite.getString(INVITE_GROUP_ID);
                if (groupId == null || groupId.isEmpty()) {
                    throw new IllegalStateException("招待先グループが見つかりません。");
                }

                Map<String, Object> member = new HashMap<>();
                member.put(MEMBER_ROLE, ROLE_FAMILY);
                member.put(MEMBER_IS_ADMIN, false);
                member.put(MEMBER_DISPLAY_NAME, finalDisplayName);
                member.put(MEMBER_JOINED_AT, FieldValue.serverTimestamp());
                member.put(MEMBER_INVITE_CODE, code);

                Map<String, Object> profile = new HashMap<>();
                profile.put(USER_ROLE, ROLE_FAMILY);
                profile.put(USER_GROUP_ID, groupId);
                profile.put(USER_DISPLAY_NAME, finalDisplayName);
                profile.put(USER_INVITE_CODE, code);
                profile.put(USER_UPDATED_AT, FieldValue.serverTimestamp());

                Map<String, Object> claimedInvite = new HashMap<>();
                claimedInvite.put(INVITE_STATUS, INVITE_STATUS_CLAIMED);
                claimedInvite.put(INVITE_CLAIMED_BY, user.getUid());
                claimedInvite.put(INVITE_CLAIMED_AT, FieldValue.serverTimestamp());

                transaction.set(groups.memberRef(groupId, user.getUid()), member);
                transaction.set(groups.profileRef(user.getUid()), profile);
                transaction.update(inviteRef, claimedInvite);
                return groupId;
            });
        });
    }

    private Task<String> createInvite(String groupId) {
        String code = generateCode();
        DocumentReference inviteRef = firestore.collection(COL_INVITES).document(code);

        Map<String, Object> invite = new HashMap<>();
        invite.put(INVITE_GROUP_ID, groupId);
        invite.put(INVITE_CREATED_BY, user.getUid());
        invite.put(INVITE_ROLE, ROLE_FAMILY);
        invite.put(INVITE_STATUS, INVITE_STATUS_ACTIVE);
        invite.put(INVITE_EXPIRES_AT, new Timestamp(
                (System.currentTimeMillis() / 1000L) + INVITE_VALID_DAYS * 24L * 60L * 60L, 0));
        invite.put(INVITE_CREATED_AT, FieldValue.serverTimestamp());

        return inviteRef.set(invite).continueWith(task -> {
            if (task.isSuccessful()) {
                return code;
            }
            Exception exception = task.getException();
            if (exception != null) {
                throw exception;
            }
            throw new IllegalStateException("招待コードを発行できませんでした。");
        });
    }

    private String sanitizeDisplayName(String displayName) {
        String safe = displayName == null ? "" : displayName.trim();
        if (safe.isEmpty()) {
            safe = user.getEmail() == null ? "家族" : user.getEmail();
        }
        if (safe.length() > MAX_DISPLAY_NAME_LENGTH) {
            safe = safe.substring(0, MAX_DISPLAY_NAME_LENGTH);
        }
        return safe;
    }

    private String generateCode() {
        StringBuilder code = new StringBuilder(INVITE_LENGTH);
        for (int index = 0; index < INVITE_LENGTH; index++) {
            code.append(INVITE_ALPHABET.charAt(random.nextInt(INVITE_ALPHABET.length())));
        }
        return code.toString();
    }

    /** 表示用の揺れ（ハイフン・小文字・空白）を取り除いた 8 文字にする。 */
    public static String normalizeCode(String rawCode) {
        return rawCode == null
                ? ""
                : rawCode.replace("-", "").trim().toUpperCase(Locale.US);
    }

    private static boolean isActiveInvite(DocumentSnapshot invite) {
        if (!invite.exists() || !INVITE_STATUS_ACTIVE.equals(invite.getString(INVITE_STATUS))) {
            return false;
        }
        Timestamp expiresAt = invite.getTimestamp(INVITE_EXPIRES_AT);
        return expiresAt != null && expiresAt.toDate().getTime() > System.currentTimeMillis();
    }
}
