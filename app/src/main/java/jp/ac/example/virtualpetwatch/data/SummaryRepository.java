package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.SlotKey;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 家族向けの読み取りモデル dailySummaries/{localDate} の購読。
 * Cloud Functions が careEvents から再計算して書く。家族は生の careEvents を読まない。
 */
public final class SummaryRepository {

    private final FirebaseFirestore firestore;

    private SummaryRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    public static SummaryRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        return new SummaryRepository(FirebaseFirestore.getInstance());
    }

    /** 当日の要約を購読する。ドキュメントが無ければ {@code null} を渡す。 */
    public ListenerRegistration listenToday(String groupId, Listener listener) {
        String localDate = LocalDate.now().toString();
        return firestore.collection(COL_GROUPS).document(groupId)
                .collection(COL_DAILY_SUMMARIES).document(localDate)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        listener.onChanged(null, localDate);
                        return;
                    }
                    listener.onChanged(parse(snapshot, localDate), localDate);
                });
    }

    @SuppressWarnings("unchecked")
    private static DailySummary parse(DocumentSnapshot doc, String localDate) {
        List<Item> items = new ArrayList<>();
        Object rawItems = doc.get(SUMMARY_ITEMS);
        if (rawItems instanceof List) {
            for (Object raw : (List<Object>) rawItems) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                Map<String, Object> m = (Map<String, Object>) raw;
                CareType type = CareType.fromId(String.valueOf(m.get(SUMMARY_ITEM_TYPE)));
                Object occurred = m.get(SUMMARY_ITEM_OCCURRED_AT);
                if (type == null || !(occurred instanceof Timestamp)) {
                    continue;
                }
                Object delay = m.get(SUMMARY_ITEM_SYNC_DELAY_SEC);
                long delaySec = delay instanceof Number ? ((Number) delay).longValue() : 0L;
                Object label = m.get(SUMMARY_ITEM_LABEL);
                // 枠の識別子。無い・種別と食い違う古い要約は先頭の枠として扱う
                Object rawId = m.get(SUMMARY_ITEM_ROUTINE_ID);
                SlotKey key = rawId instanceof String ? SlotKey.parse((String) rawId) : null;
                String routineId = key != null && key.getType() == type ? key.toString() : type.getId();
                items.add(new Item(type, routineId, label == null ? type.getId() : String.valueOf(label),
                        (Timestamp) occurred, delaySec));
            }
        }

        // 枠の識別子（"meal", "meal_1" …）ごとの状態
        Map<String, RoutineStatus> routineStatus = new LinkedHashMap<>();
        Object rawStatus = doc.get(SUMMARY_ROUTINE_STATUS);
        if (rawStatus instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) rawStatus).entrySet()) {
                if (SlotKey.parse(e.getKey()) != null) {
                    routineStatus.put(e.getKey(), RoutineStatus.from(String.valueOf(e.getValue())));
                }
            }
        }

        return new DailySummary(
                localDate,
                Collections.unmodifiableList(items),
                routineStatus,
                doc.getString(SUMMARY_PET_STATE),
                SUMMARY_DEVICE_SYNC_SYNCED.equals(doc.getString(SUMMARY_DEVICE_SYNC)),
                doc.getString(SUMMARY_TIME_ZONE),
                doc.getTimestamp(SUMMARY_UPDATED_AT)
        );
    }

    public interface Listener {
        void onChanged(DailySummary summary, String localDate);

        void onError(Exception error);
    }

    public enum RoutineStatus {
        DONE, WAITING, UNCONFIRMED, DISABLED;

        static RoutineStatus from(String value) {
            switch (value) {
                case "done":
                    return DONE;
                case "unconfirmed":
                    return UNCONFIRMED;
                case "disabled":
                    return DISABLED;
                case "waiting":
                default:
                    return WAITING;
            }
        }
    }

    /** タイムラインの 1 行 */
    public static final class Item {
        public final CareType type;
        /** 時刻の枠の識別子（"meal", "meal_1" …） */
        public final String routineId;
        public final String label;
        public final Timestamp occurredAt;
        /** サーバー到着が端末操作より遅れた秒数（10 分以上なら「あとから届いた」） */
        public final long syncDelaySec;

        Item(CareType type, String routineId, String label, Timestamp occurredAt, long syncDelaySec) {
            this.type = type;
            this.routineId = routineId;
            this.label = label;
            this.occurredAt = occurredAt;
            this.syncDelaySec = syncDelaySec;
        }
    }

    public static final class DailySummary {
        public final String localDate;
        public final List<Item> items;
        /** 枠の識別子ごとの状態（done / waiting / unconfirmed / disabled） */
        public final Map<String, RoutineStatus> routineStatus;
        /** hungry / normal / sleeping。未設定なら null */
        public final String petState;
        /** 高齢者端末と一定時間内に連絡が取れているか（false は「未同期」。健康の話ではない） */
        public final boolean deviceSynced;
        /** グループの timezone（例 Asia/Tokyo）。本人側の時刻で表示するために使う。未設定なら null */
        public final String timeZone;
        public final Timestamp updatedAt;

        DailySummary(String localDate, List<Item> items, Map<String, RoutineStatus> routineStatus,
                     String petState, boolean deviceSynced, String timeZone, Timestamp updatedAt) {
            this.localDate = localDate;
            this.items = items;
            this.routineStatus = routineStatus;
            this.petState = petState;
            this.deviceSynced = deviceSynced;
            this.timeZone = timeZone;
            this.updatedAt = updatedAt;
        }

        public int unconfirmedCount() {
            int n = 0;
            for (RoutineStatus s : routineStatus.values()) {
                if (s == RoutineStatus.UNCONFIRMED) {
                    n++;
                }
            }
            return n;
        }
    }
}
