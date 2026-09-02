package jp.ac.example.virtualpetwatch;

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

/**
 * Handles the first version of the family invitation flow.
 *
 * The elder's Firebase UID remains the temporary group ID. The invitation
 * itself is stored at invites/{code}; claiming it atomically adds the family
 * member and marks the code as used.
 */
public final class FamilyInviteRepository {

    private static final String INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int INVITE_LENGTH = 8;
    private static final long INVITE_VALID_DAYS = 7L;

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;
    private final CareEventRepository careEventRepository;
    private final SecureRandom random = new SecureRandom();

    private FamilyInviteRepository(
            FirebaseFirestore firestore,
            FirebaseUser user,
            CareEventRepository careEventRepository
    ) {
        this.firestore = firestore;
        this.user = user;
        this.careEventRepository = careEventRepository;
    }

    public static FamilyInviteRepository create(Context context) {
        if (!FirebaseAuthRepository.isConfigured(context)) {
            return null;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        CareEventRepository careEvents = CareEventRepository.create(context);
        if (currentUser == null || careEvents == null) {
            return null;
        }
        return new FamilyInviteRepository(
                FirebaseFirestore.getInstance(),
                currentUser,
                careEvents
        );
    }

    /** Creates a one-use invitation code valid for seven days. */
    public Task<String> createInvite() {
        return careEventRepository.ensurePersonalGroup()
                .continueWithTask(setupTask -> {
                    if (!setupTask.isSuccessful()) {
                        Exception exception = setupTask.getException();
                        return Tasks.forException(exception == null
                                ? new IllegalStateException("グループの準備に失敗しました。")
                                : exception);
                    }
                    return createInvite(user.getUid());
                });
    }

    /**
     * Claims an active invitation and adds the current user as a family member.
     * The invite update and membership writes are one Firestore transaction.
     */
    public Task<String> claimInvite(String rawCode, String displayName) {
        String code = normalizeCode(rawCode);
        if (code.length() != INVITE_LENGTH) {
            return Tasks.forException(new IllegalArgumentException(
                    "招待コードは8文字で入力してください。"));
        }

        DocumentReference inviteRef = firestore.collection("invites").document(code);
        String safeDisplayName = displayName == null ? "" : displayName.trim();
        if (safeDisplayName.isEmpty()) {
            safeDisplayName = user.getEmail() == null ? "家族" : user.getEmail();
        }
        if (safeDisplayName.length() > 80) {
            safeDisplayName = safeDisplayName.substring(0, 80);
        }
        final String finalDisplayName = safeDisplayName;

        return inviteRef.get().continueWithTask(inviteTask -> {
            if (!inviteTask.isSuccessful()) {
                Exception exception = inviteTask.getException();
                return Tasks.forException(exception == null
                        ? new IllegalStateException("招待コードを確認できませんでした。")
                        : exception);
            }

            DocumentSnapshot invite = inviteTask.getResult();
            if (!isActiveInvite(invite)) {
                return Tasks.forException(new IllegalArgumentException(
                        "招待コードが無効か、有効期限が切れています。"));
            }

            return firestore.runTransaction(transaction -> {
                DocumentSnapshot latestInvite = transaction.get(inviteRef);
                if (!isActiveInvite(latestInvite)) {
                    throw new IllegalArgumentException(
                            "招待コードが無効か、すでに使用されています。");
                }

                String groupId = latestInvite.getString("groupId");
                if (groupId == null || groupId.isEmpty()) {
                    throw new IllegalStateException("招待先グループが見つかりません。");
                }

                DocumentReference memberRef = firestore.collection("groups")
                        .document(groupId)
                        .collection("members")
                        .document(user.getUid());
                DocumentReference profileRef = firestore.collection("users")
                        .document(user.getUid());

                Map<String, Object> member = new HashMap<>();
                member.put("role", "family");
                member.put("isAdmin", false);
                member.put("displayName", finalDisplayName);
                member.put("joinedAt", FieldValue.serverTimestamp());
                member.put("inviteCode", code);

                Map<String, Object> profile = new HashMap<>();
                profile.put("role", "family");
                profile.put("groupId", groupId);
                profile.put("displayName", finalDisplayName);
                profile.put("inviteCode", code);
                profile.put("updatedAt", FieldValue.serverTimestamp());

                Map<String, Object> claimedInvite = new HashMap<>();
                claimedInvite.put("status", "claimed");
                claimedInvite.put("claimedBy", user.getUid());
                claimedInvite.put("claimedAt", FieldValue.serverTimestamp());

                transaction.set(memberRef, member);
                transaction.set(profileRef, profile);
                transaction.update(inviteRef, claimedInvite);
                return groupId;
            });
        });
    }

    /** Returns the current user's role and shared group, if already registered. */
    public Task<Membership> loadMembership() {
        DocumentReference profileRef = firestore.collection("users").document(user.getUid());
        return profileRef.get().continueWith(task -> {
            if (!task.isSuccessful()) {
                Exception exception = task.getException();
                throw exception == null
                        ? new IllegalStateException("ユーザー情報を取得できませんでした。")
                        : exception;
            }

            DocumentSnapshot profile = task.getResult();
            if (!profile.exists()) {
                return null;
            }
            return new Membership(
                    profile.getString("role"),
                    profile.getString("groupId")
            );
        });
    }

    public static final class Membership {
        private final String role;
        private final String groupId;

        private Membership(String role, String groupId) {
            this.role = role;
            this.groupId = groupId;
        }

        public String getRole() {
            return role;
        }

        public String getGroupId() {
            return groupId;
        }
    }

    private Task<String> createInvite(String groupId) {
        String code = generateCode();
        DocumentReference inviteRef = firestore.collection("invites").document(code);

        Map<String, Object> invite = new HashMap<>();
        invite.put("groupId", groupId);
        invite.put("createdBy", user.getUid());
        invite.put("role", "family");
        invite.put("status", "active");
        invite.put("expiresAt", new Timestamp(
                (System.currentTimeMillis() / 1000L) + INVITE_VALID_DAYS * 24L * 60L * 60L,
                0
        ));
        invite.put("createdAt", FieldValue.serverTimestamp());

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

    private String generateCode() {
        StringBuilder code = new StringBuilder(INVITE_LENGTH);
        for (int index = 0; index < INVITE_LENGTH; index++) {
            code.append(INVITE_ALPHABET.charAt(
                    random.nextInt(INVITE_ALPHABET.length())));
        }
        return code.toString();
    }

    private static String normalizeCode(String rawCode) {
        return rawCode == null
                ? ""
                : rawCode.replace("-", "")
                .trim()
                .toUpperCase(Locale.US);
    }

    private static boolean isActiveInvite(DocumentSnapshot invite) {
        if (!invite.exists()
                || !"active".equals(invite.getString("status"))) {
            return false;
        }
        Timestamp expiresAt = invite.getTimestamp("expiresAt");
        return expiresAt != null && expiresAt.toDate().getTime() > System.currentTimeMillis();
    }
}
