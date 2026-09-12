package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.time.LocalTime;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 生活リズム（groups/{groupId}/routines/{type}）の購読と保存。
 *
 * 家族が設定し、本人の端末はペット状態の判定とおねがい通知に使う。
 * Cloud Functions も同じ値で確認判定を行う（architecture-v2.md §7）。
 * 無い種別は {@link RoutineSchedule#defaultFor(CareType)} で補う。
 */
public final class RoutineRepository {

    private final FirebaseFirestore firestore;
    private final FirebaseUser user;

    private RoutineRepository(FirebaseFirestore firestore, FirebaseUser user) {
        this.firestore = firestore;
        this.user = user;
    }

    public static RoutineRepository create(Context context) {
        if (!AuthRepository.isConfigured(context)) {
            return null;
        }
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return null;
        }
        return new RoutineRepository(FirebaseFirestore.getInstance(), currentUser);
    }

    /** グループの生活リズムを購読する。常に 4 種別すべてを返す（未設定は既定値）。 */
    public ListenerRegistration listen(String groupId, Listener listener) {
        return firestore.collection(COL_GROUPS).document(groupId)
                .collection(COL_ROUTINES)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    Map<CareType, RoutineSchedule> routines = defaults();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            RoutineSchedule schedule = parse(doc);
                            if (schedule != null) {
                                routines.put(schedule.getType(), schedule);
                            }
                        }
                    }
                    listener.onChanged(routines);
                });
    }

    /** 4 種別をまとめて保存する（家族のみ。ルールで検証される）。 */
    public Task<Void> saveAll(String groupId, Collection<RoutineSchedule> schedules) {
        WriteBatch batch = firestore.batch();
        for (RoutineSchedule schedule : schedules) {
            Map<String, Object> data = new HashMap<>();
            data.put(ROUTINE_TYPE, schedule.getType().getId());
            data.put(ROUTINE_EXPECTED_TIME, schedule.expectedTimeText());
            data.put(ROUTINE_GRACE_MINUTES, schedule.getGraceMinutes());
            data.put(ROUTINE_ENABLED, schedule.isEnabled());
            data.put(ROUTINE_PROMPT_ENABLED, schedule.isPromptEnabled());
            data.put(ROUTINE_UPDATED_BY, user.getUid());
            data.put(ROUTINE_UPDATED_AT, FieldValue.serverTimestamp());
            batch.set(firestore.collection(COL_GROUPS).document(groupId)
                    .collection(COL_ROUTINES).document(schedule.getType().getId()), data);
        }
        return batch.commit();
    }

    public static Map<CareType, RoutineSchedule> defaults() {
        Map<CareType, RoutineSchedule> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            map.put(type, RoutineSchedule.defaultFor(type));
        }
        return map;
    }

    private static RoutineSchedule parse(DocumentSnapshot doc) {
        CareType type = CareType.fromId(doc.getId());
        LocalTime expected = RoutineSchedule.parseTime(doc.getString(ROUTINE_EXPECTED_TIME));
        if (type == null || expected == null) {
            return null;
        }
        Long grace = doc.getLong(ROUTINE_GRACE_MINUTES);
        int graceMinutes = grace == null ? RoutineSchedule.defaultFor(type).getGraceMinutes()
                : (int) Math.max(RoutineSchedule.MIN_GRACE_MINUTES,
                Math.min(RoutineSchedule.MAX_GRACE_MINUTES, grace));
        Boolean enabled = doc.getBoolean(ROUTINE_ENABLED);
        Boolean prompt = doc.getBoolean(ROUTINE_PROMPT_ENABLED);
        return new RoutineSchedule(type, expected, graceMinutes,
                enabled == null || enabled, prompt == null || prompt);
    }

    public interface Listener {
        void onChanged(Map<CareType, RoutineSchedule> routines);

        void onError(Exception error);
    }
}
