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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.domain.SlotKey;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 生活リズム（groups/{groupId}/routines/{type}）の購読と保存。
 *
 * 家族が設定し、本人の端末はペット状態の判定とおねがい通知に使う。
 * Cloud Functions も同じ値で確認判定を行う（architecture-v2.md §7）。
 *
 * <p>1 種別に時刻の枠を複数持てる（{@code slots} 配列。起床・おやすみは 1 つ、ほかは 4 つまで）。
 * 旧形式（直下の expectedTime など）は先頭の枠として読み、保存時は先頭の枠の写しを直下にも
 * 書いておく（古いアプリや集計スクリプトが読めるように）。無い種別は既定値で補う。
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

    /** グループの生活リズムを購読する。常に全種別を返す（未設定は既定値）。 */
    public ListenerRegistration listen(String groupId, Listener listener) {
        return firestore.collection(COL_GROUPS).document(groupId)
                .collection(COL_ROUTINES)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    Map<CareType, List<RoutineSchedule>> parsed = new EnumMap<>(CareType.class);
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            CareType type = CareType.fromId(doc.getId());
                            if (type == null) {
                                continue;
                            }
                            List<RoutineSchedule> slots = parse(type, doc);
                            if (!slots.isEmpty()) {
                                parsed.put(type, slots);
                            }
                        }
                    }
                    listener.onChanged(Routines.of(parsed));
                });
    }

    /** 全種別をまとめて保存する（家族のみ。ルールで検証される）。 */
    public Task<Void> saveAll(String groupId, Routines routines) {
        WriteBatch batch = firestore.batch();
        for (CareType type : CareType.values()) {
            List<RoutineSchedule> slots = routines.slotsOf(type);
            List<Map<String, Object>> slotData = new ArrayList<>();
            for (RoutineSchedule slot : slots) {
                Map<String, Object> s = new HashMap<>();
                s.put(ROUTINE_EXPECTED_TIME, slot.expectedTimeText());
                s.put(ROUTINE_GRACE_MINUTES, slot.getGraceMinutes());
                s.put(ROUTINE_ENABLED, slot.isEnabled());
                s.put(ROUTINE_PROMPT_ENABLED, slot.isPromptEnabled());
                slotData.add(s);
            }
            RoutineSchedule first = slots.get(0);
            Map<String, Object> data = new HashMap<>();
            data.put(ROUTINE_TYPE, type.getId());
            data.put(ROUTINE_SLOTS, slotData);
            // 先頭の枠の写し（旧形式の読み手のため）
            data.put(ROUTINE_EXPECTED_TIME, first.expectedTimeText());
            data.put(ROUTINE_GRACE_MINUTES, first.getGraceMinutes());
            data.put(ROUTINE_ENABLED, first.isEnabled());
            data.put(ROUTINE_PROMPT_ENABLED, first.isPromptEnabled());
            data.put(ROUTINE_UPDATED_BY, user.getUid());
            data.put(ROUTINE_UPDATED_AT, FieldValue.serverTimestamp());
            batch.set(firestore.collection(COL_GROUPS).document(groupId)
                    .collection(COL_ROUTINES).document(type.getId()), data);
        }
        return batch.commit();
    }

    /**
     * slots 配列があればそれを、無ければ直下の値を先頭の枠として読む。
     * 不正な枠は捨てる（1 つも残らなければ空 → 呼び出し側が既定値にする）。
     */
    @SuppressWarnings("unchecked")
    private static List<RoutineSchedule> parse(CareType type, DocumentSnapshot doc) {
        List<RoutineSchedule> out = new ArrayList<>();
        Object raw = doc.get(ROUTINE_SLOTS);
        if (raw instanceof List && !((List<?>) raw).isEmpty()) {
            for (Object item : (List<Object>) raw) {
                if (!(item instanceof Map)) {
                    continue;
                }
                if (out.size() >= SlotKey.maxSlotsFor(type)) {
                    break;
                }
                Map<String, Object> m = (Map<String, Object>) item;
                RoutineSchedule slot = toSlot(type, out.size(),
                        m.get(ROUTINE_EXPECTED_TIME), m.get(ROUTINE_GRACE_MINUTES),
                        m.get(ROUTINE_ENABLED), m.get(ROUTINE_PROMPT_ENABLED));
                // 不正な枠は位置を保ったまま無効にする（飛ばすと後ろの枠の識別子がずれ、本人の記録と食い違う）
                out.add(slot != null ? slot : disabledPlaceholder(type, out.size()));
            }
            return out;
        }
        RoutineSchedule legacy = toSlot(type, 0,
                doc.get(ROUTINE_EXPECTED_TIME), doc.get(ROUTINE_GRACE_MINUTES),
                doc.get(ROUTINE_ENABLED), doc.get(ROUTINE_PROMPT_ENABLED));
        if (legacy != null) {
            out.add(legacy);
        }
        return out;
    }

    /** 読めなかった枠の代わり。既定の時刻で、確認もおねがいもしない */
    private static RoutineSchedule disabledPlaceholder(CareType type, int index) {
        return new RoutineSchedule(type, index, RoutineSchedule.defaultFor(type).getExpectedTime(), 0, false, false);
    }

    private static RoutineSchedule toSlot(CareType type, int index, Object time, Object grace,
                                          Object enabled, Object prompt) {
        LocalTime expected = time instanceof String ? RoutineSchedule.parseTime((String) time) : null;
        if (expected == null) {
            return null;
        }
        int graceMinutes = grace instanceof Number
                ? (int) Math.max(RoutineSchedule.MIN_GRACE_MINUTES,
                Math.min(RoutineSchedule.MAX_GRACE_MINUTES, ((Number) grace).longValue()))
                : RoutineSchedule.defaultFor(type).getGraceMinutes();
        boolean isEnabled = !(enabled instanceof Boolean) || (Boolean) enabled;
        boolean isPrompt = !(prompt instanceof Boolean) || (Boolean) prompt;
        return new RoutineSchedule(type, index, expected, graceMinutes, isEnabled, isPrompt);
    }

    public interface Listener {
        void onChanged(Routines routines);

        void onError(Exception error);
    }
}
