package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

import jp.ac.example.virtualpetwatch.domain.PetSpecies;

import static jp.ac.example.virtualpetwatch.data.FirestoreFields.*;

/**
 * 本人のペット（groups/{groupId}/pet 配下）。本人の端末だけが使う。
 *
 * <ul>
 *   <li>pet/profile: 選んだ種類。本人が書く</li>
 *   <li>pet/growth: 成長ポイントの合計。Functions だけが書き、ここでは読むだけ</li>
 * </ul>
 */
public final class PetRepository {

    private final GroupRepository groups;

    private PetRepository(GroupRepository groups) {
        this.groups = groups;
    }

    public static PetRepository create(Context context) {
        GroupRepository groups = GroupRepository.create(context);
        return groups == null ? null : new PetRepository(groups);
    }

    public Task<Void> saveSpecies(PetSpecies species) {
        Map<String, Object> data = new HashMap<>();
        data.put(PET_SPECIES, species.getId());
        data.put(PET_UPDATED_AT, FieldValue.serverTimestamp());
        return petRef(DOC_PET_PROFILE).set(data);
    }

    /** 選んだ種類と成長を購読する。呼び出し側は onStop で remove すること。 */
    public ListenerRegistration listen(Listener listener) {
        ListenerRegistration profile = petRef(DOC_PET_PROFILE).addSnapshotListener((snapshot, error) -> {
            // 読めないとき（通信・権限）は何もしない。画面は端末の控えか既定の子で続ける
            if (error != null || snapshot == null) {
                return;
            }
            if (snapshot.exists()) {
                PetSpecies species = PetSpecies.fromId(snapshot.getString(PET_SPECIES));
                if (species != null) {
                    listener.onSpecies(species);
                }
            } else if (!snapshot.getMetadata().isFromCache()) {
                // 「まだ選んでいない」と言えるのは、サーバーに確かめられたときだけ
                listener.onNotChosen();
            }
        });
        ListenerRegistration growth = petRef(DOC_PET_GROWTH).addSnapshotListener((snapshot, error) -> {
            if (error != null || snapshot == null || !snapshot.exists()) {
                return;
            }
            Long points = snapshot.getLong(PET_POINTS);
            if (points != null) {
                listener.onPoints(points);
            }
        });
        return () -> {
            profile.remove();
            growth.remove();
        };
    }

    private DocumentReference petRef(String document) {
        return groups.groupRef(groups.getUid()).collection(COL_PET).document(document);
    }

    public interface Listener {
        void onSpecies(PetSpecies species);

        void onNotChosen();

        void onPoints(long points);
    }
}
