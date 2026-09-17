package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 1 タップの行動記録（careEvents）の保存と当日分の購読。
 *
 * MVP では「種別 × 日付」で 1 ドキュメント（{@code {type}_{yyyy-MM-dd}}）。
 * 同じボタンを再度押しても件数は増えず、時刻だけ更新される。
 *
 * <p>同期状態はクライアントが書かない。オフライン時は Firestore の永続化キューに
 * 溜まり、購読側は {@link CareEvent#isPendingWrite()} で「送信待ち」を表示する。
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

    public String getGroupId() {
        return groups.getUid();
    }

    /**
     * 記録を保存する。返る Task はサーバーに届いた時点で完了する（オフライン中は完了しない）。
     * 失敗は権限エラーなど本当の失敗だけで、通信断は失敗にならない。
     *
     * @param type  行動種別
     * @param label 画面に表示したボタン名（記録の可読性のため保存する）
     */
    public Task<DocumentReference> saveCareEvent(CareType type, String label) {
        return saveCareEvent(type, label, TRIGGER_SPONTANEOUS);
    }

    /**
     * @param triggerSource 行動のきっかけ（spontaneous / pet_prompt / family_prompt）。
     *                      自発行動率の評価に使う（evaluation.md §3）。家族には見せない
     */
    public Task<DocumentReference> saveCareEvent(CareType type, String label, String triggerSource) {
        if (type == null) {
            return Tasks.forException(new IllegalArgumentException("未対応の行動種別です。"));
        }

        String localDate = LocalDate.now().toString();
        String uid = groups.getUid();
        DocumentReference eventRef = eventRef(type, localDate);

        Map<String, Object> event = new HashMap<>();
        event.put(EVENT_ROUTINE_ID, type.getId());
        event.put(EVENT_TYPE, type.getId());
        event.put(EVENT_ACTOR_UID, uid);
        event.put(EVENT_TRIGGER_SOURCE, triggerSource);
        Timestamp now = Timestamp.now();
        event.put(EVENT_OCCURRED_AT, now);
        event.put(EVENT_TTL_AT, new Timestamp(now.getSeconds() + RETENTION_DAYS * 24L * 60L * 60L, 0));
        event.put(EVENT_CREATED_AT, FieldValue.serverTimestamp());
        event.put(EVENT_UPDATED_AT, FieldValue.serverTimestamp());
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

    /**
     * 当日分を購読する。ローカル書込（送信待ち）も含めて即座に通知され、
     * サーバーに届くと {@code isPendingWrite=false} で再通知される。
     * 送信待ちはイベント単位（{@link CareEvent#isPendingWrite()}）で判定する。
     * 呼び出し側は onStop で {@link ListenerRegistration#remove()} すること。
     */
    public ListenerRegistration listenToday(Listener listener) {
        String localDate = LocalDate.now().toString();
        return groups.groupRef(groups.getUid())
                .collection(COL_CARE_EVENTS)
                .whereEqualTo(EVENT_LOCAL_DATE, localDate)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        listener.onError(error == null
                                ? new IllegalStateException("今日の記録を取得できませんでした。")
                                : error);
                        return;
                    }
                    List<CareEvent> events = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        CareType type = CareType.fromId(document.getString(EVENT_TYPE));
                        if (type == null) {
                            continue;
                        }
                        String label = document.getString(EVENT_LABEL);
                        events.add(new CareEvent(
                                type,
                                label == null ? type.getId() : label,
                                document.getTimestamp(EVENT_OCCURRED_AT),
                                document.getMetadata().hasPendingWrites()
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
                    listener.onChanged(events);
                });
    }

    private DocumentReference eventRef(CareType type, String localDate) {
        return groups.groupRef(groups.getUid())
                .collection(COL_CARE_EVENTS)
                .document(type.getId() + "_" + localDate);
    }

    /** 当日分の変化を受け取る。 */
    public interface Listener {
        /** @param events 発生時刻順の当日分 */
        void onChanged(List<CareEvent> events);

        void onError(Exception error);
    }

    /** 読み込んだ行動記録 1 件。 */
    public static final class CareEvent {
        private final CareType type;
        private final String label;
        private final Timestamp occurredAt;
        private final boolean pendingWrite;

        CareEvent(CareType type, String label, Timestamp occurredAt, boolean pendingWrite) {
            this.type = type;
            this.label = label;
            this.occurredAt = occurredAt;
            this.pendingWrite = pendingWrite;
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

        /** まだサーバーに届いていない（送信待ち）か。 */
        public boolean isPendingWrite() {
            return pendingWrite;
        }
    }
}
