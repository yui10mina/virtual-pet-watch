package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.List;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 家族向けの確認通知の履歴（groups/{g}/notifications）。Cloud Functions が書き、家族は読むだけ。
 */
public final class NotificationRepository {

    private static final int LIMIT = 20;

    private final FirebaseFirestore firestore;

    private NotificationRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    public static NotificationRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        return new NotificationRepository(FirebaseFirestore.getInstance());
    }

    /** 新しい順に最大 20 件を購読する。 */
    public ListenerRegistration listenRecent(String groupId, Listener listener) {
        return firestore.collection(COL_GROUPS).document(groupId)
                .collection(COL_NOTIFICATIONS)
                .orderBy(NOTIFICATION_CREATED_AT, Query.Direction.DESCENDING)
                .limit(LIMIT)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        listener.onError(error == null
                                ? new IllegalStateException("お知らせを取得できませんでした。")
                                : error);
                        return;
                    }
                    List<Item> items = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String message = doc.getString(NOTIFICATION_MESSAGE);
                        if (message == null) {
                            continue;
                        }
                        items.add(new Item(
                                doc.getId(),
                                doc.getString(NOTIFICATION_KIND),
                                doc.getString(NOTIFICATION_ROUTINE_ID),
                                doc.getString(NOTIFICATION_LOCAL_DATE),
                                message,
                                doc.getString(NOTIFICATION_STATE),
                                doc.getTimestamp(NOTIFICATION_CREATED_AT)));
                    }
                    listener.onChanged(items);
                });
    }

    public interface Listener {
        void onChanged(List<Item> items);

        void onError(Exception error);
    }

    public static final class Item {
        public final String id;
        public final String kind;
        public final String routineId;
        public final String localDate;
        public final String message;
        public final String state;
        public final Timestamp createdAt;

        Item(String id, String kind, String routineId, String localDate, String message,
             String state, Timestamp createdAt) {
            this.id = id;
            this.kind = kind;
            this.routineId = routineId;
            this.localDate = localDate;
            this.message = message;
            this.state = state;
            this.createdAt = createdAt;
        }
    }
}
