package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.QuerySnapshot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 1 タップの行動記録（careEvents）の保存と当日分の読み込み。
 *
 * MVP では「種別 × 日付」で 1 ドキュメント（{@code {type}_{yyyy-MM-dd}}）。
 * 同じボタンを再度押しても件数は増えず、時刻だけ更新される。
 */
public final class CareEventRepository {

    private final GroupRepository groups;

    private CareEventRepository(GroupRepository groups) {
        this.groups = groups;
    }

    public static CareEventRepository create(Context context) {
        GroupRepository groups = GroupRepository.create(context);
        if (groups == null) {
            return null;
        }
        return new CareEventRepository(groups);
    }

    /**
     * @param type  行動種別
     * @param label 画面に表示したボタン名（記録の可読性のため保存する）
     */
    public Task<DocumentReference> saveCareEvent(CareType type, String label) {
        if (type == null) {
            return Tasks.forException(new IllegalArgumentException("未対応の行動種別です。"));
        }

        String localDate = LocalDate.now().toString();
        String groupId = groups.getUid();
        String uid = groups.getUid();
        DocumentReference eventRef = groups.groupRef(groupId)
                .collection(COL_CARE_EVENTS)
                .document(type.getId() + "_" + localDate);

        Map<String, Object> event = new HashMap<>();
        event.put(EVENT_ROUTINE_ID, type.getId());
        event.put(EVENT_TYPE, type.getId());
        event.put(EVENT_ACTOR_UID, uid);
        event.put(EVENT_TRIGGER_SOURCE, TRIGGER_SPONTANEOUS);
        event.put(EVENT_OCCURRED_AT, Timestamp.now());
        event.put(EVENT_CREATED_AT, FieldValue.serverTimestamp());
        // TODO(A-06): syncedAt / syncState はクライアントが書かず、サーバー側で派生させる
        event.put(EVENT_SYNCED_AT, FieldValue.serverTimestamp());
        event.put(EVENT_SYNC_STATE, SYNC_STATE_SYNCED);
        event.put(EVENT_SOURCE, SOURCE_ELDER_APP);
        event.put(EVENT_LABEL, label);
        event.put(EVENT_LOCAL_DATE, localDate);

        return groups.ensurePersonalGroup().continueWithTask(setupTask -> {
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

    /** ログイン中の高齢者の当日分を、発生時刻順で返す。 */
    public Task<List<CareEvent>> loadTodayCareEvents() {
        String localDate = LocalDate.now().toString();
        return groups.groupRef(groups.getUid())
                .collection(COL_CARE_EVENTS)
                .whereEqualTo(EVENT_LOCAL_DATE, localDate)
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
                        CareType type = CareType.fromId(document.getString(EVENT_TYPE));
                        if (type == null) {
                            continue;
                        }
                        String label = document.getString(EVENT_LABEL);
                        events.add(new CareEvent(
                                type,
                                label == null ? type.getId() : label,
                                document.getTimestamp(EVENT_OCCURRED_AT)
                        ));
                    }
                    Collections.sort(events, (left, right) -> {
                        Timestamp a = left.getOccurredAt();
                        Timestamp b = right.getOccurredAt();
                        if (a == null && b == null) {
                            return 0;
                        }
                        if (a == null) {
                            return 1;
                        }
                        if (b == null) {
                            return -1;
                        }
                        return a.compareTo(b);
                    });
                    return events;
                });
    }

    /** 読み込んだ行動記録 1 件。 */
    public static final class CareEvent {
        private final CareType type;
        private final String label;
        private final Timestamp occurredAt;

        CareEvent(CareType type, String label, Timestamp occurredAt) {
            this.type = type;
            this.label = label;
            this.occurredAt = occurredAt;
        }

        public CareType getType() {
            return type;
        }

        public String getLabel() {
            return label;
        }

        public Timestamp getOccurredAt() {
            return occurredAt;
        }
    }
}
