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
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Saves one-tap care events to Firestore.
 *
 * Until the invitation flow is implemented, each authenticated user gets a
 * personal group whose id is the Firebase UID. This keeps the data model
 * compatible with groups/{groupId}/careEvents while avoiding a fake family
 * member relationship.
 */
public final class CareEventRepository {

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;

    private CareEventRepository(FirebaseFirestore firestore, FirebaseUser user) {
        this.firestore = firestore;
        this.user = user;
    }

    public static CareEventRepository create(Context context) {
        if (!FirebaseAuthRepository.isConfigured(context)) {
            return null;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return null;
        }
        return new CareEventRepository(FirebaseFirestore.getInstance(), currentUser);
    }

    public Task<DocumentReference> saveCareEvent(String label) {
        String type = typeForLabel(label);
        if ("other".equals(type)) {
            return Tasks.forException(new IllegalArgumentException("未対応の行動種別です。"));
        }

        String localDate = LocalDate.now().toString();
        String groupId = user.getUid();

        DocumentReference groupRef = firestore.collection("groups").document(groupId);
        DocumentReference memberRef = groupRef.collection("members").document(user.getUid());
        DocumentReference profileRef = firestore.collection("users").document(user.getUid());

        // One scheduled care action is unique per type and local date for the MVP.
        DocumentReference eventRef = groupRef.collection("careEvents")
                .document(type + "_" + localDate);

        Map<String, Object> event = new HashMap<>();
        event.put("routineId", type);
        event.put("type", type);
        event.put("actorUid", user.getUid());
        event.put("triggerSource", "spontaneous");
        event.put("occurredAt", Timestamp.now());
        event.put("createdAt", FieldValue.serverTimestamp());
        event.put("syncedAt", FieldValue.serverTimestamp());
        event.put("syncState", "synced");
        event.put("source", "elder_app");
        event.put("label", label);
        event.put("localDate", localDate);

        return ensurePersonalGroup(groupRef, memberRef, profileRef, groupId)
                .continueWithTask(setupTask -> {
                    if (!setupTask.isSuccessful()) {
                        Exception exception = setupTask.getException();
                        return Tasks.forException(exception == null
                                ? new IllegalStateException("個人グループの準備に失敗しました。")
                                : exception);
                    }

                    return eventRef.set(event).continueWith(eventTask -> {
                        if (!eventTask.isSuccessful()) {
                            Exception exception = eventTask.getException();
                            if (exception != null) {
                                throw exception;
                            }
                            throw new IllegalStateException("行動記録の保存に失敗しました。");
                        }
                        return eventRef;
                    });
                });
    }

    /**
     * Creates the authenticated elder's personal group when it does not exist.
     *
     * The invitation MVP uses this group as the shared group until a dedicated
     * group-creation flow is introduced.
     */
    public Task<Void> ensurePersonalGroup() {
        String groupId = user.getUid();
        DocumentReference groupRef = firestore.collection("groups").document(groupId);
        DocumentReference memberRef = groupRef.collection("members").document(user.getUid());
        DocumentReference profileRef = firestore.collection("users").document(user.getUid());
        return ensurePersonalGroup(groupRef, memberRef, profileRef, groupId);
    }

    /**
     * Loads the authenticated user's care events for the current local day.
     *
     * The MVP uses one document per care type and day, so this query restores
     * the small set of events needed to rebuild the pet screen after relaunch.
     */
    public Task<List<CareEvent>> loadTodayCareEvents() {
        String localDate = LocalDate.now().toString();
        return firestore.collection("groups")
                .document(user.getUid())
                .collection("careEvents")
                .whereEqualTo("localDate", localDate)
                .get()
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        Exception exception = task.getException();
                        throw exception == null
                                ? new IllegalStateException("今日の記録を取得できませんでした。")
                                : exception;
                    }

                    List<CareEvent> events = new ArrayList<>();
                    QuerySnapshot snapshot = task.getResult();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        String type = document.getString("type");
                        if (type == null) {
                            continue;
                        }
                        String label = document.getString("label");
                        events.add(new CareEvent(
                                type,
                                label == null ? type : label,
                                document.getTimestamp("occurredAt")
                        ));
                    }
                    Collections.sort(events, (left, right) -> {
                        if (left.getOccurredAt() == null && right.getOccurredAt() == null) {
                            return 0;
                        }
                        if (left.getOccurredAt() == null) {
                            return 1;
                        }
                        if (right.getOccurredAt() == null) {
                            return -1;
                        }
                        return left.getOccurredAt().compareTo(right.getOccurredAt());
                    });
                    return events;
                });
    }

    public static final class CareEvent {
        private final String type;
        private final String label;
        private final Timestamp occurredAt;

        private CareEvent(String type, String label, Timestamp occurredAt) {
            this.type = type;
            this.label = label;
            this.occurredAt = occurredAt;
        }

        public String getType() {
            return type;
        }

        public String getLabel() {
            return label;
        }

        public Timestamp getOccurredAt() {
            return occurredAt;
        }
    }

    private Task<Void> ensurePersonalGroup(
            DocumentReference groupRef,
            DocumentReference memberRef,
            DocumentReference profileRef,
            String groupId
    ) {
        return groupRef.get().continueWithTask(groupTask -> {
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
            group.put("name", "個人用グループ");
            group.put("timezone", java.util.TimeZone.getDefault().getID());
            group.put("createdAt", FieldValue.serverTimestamp());

            Map<String, Object> member = new HashMap<>();
            member.put("role", "elder");
            member.put("isAdmin", true);
            member.put("displayName", "利用者");
            member.put("joinedAt", FieldValue.serverTimestamp());

            Map<String, Object> profile = new HashMap<>();
            profile.put("role", "elder");
            profile.put("groupId", groupId);
            profile.put("updatedAt", FieldValue.serverTimestamp());

            WriteBatch batch = firestore.batch();
            batch.set(groupRef, group);
            batch.set(memberRef, member);
            batch.set(profileRef, profile);
            return batch.commit();
        });
    }

    private static String typeForLabel(String label) {
        switch (label) {
            case "起床":
                return "wake";
            case "ごはん":
                return "meal";
            case "おさんぽ":
                return "walk";
            case "おやすみ":
                return "sleep";
            default:
                return "other";
        }
    }
}
