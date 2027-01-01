package jp.ac.example.virtualpetwatch.ui.elder;

import android.content.Context;
import android.content.SharedPreferences;

import jp.ac.example.virtualpetwatch.domain.PetGrowth;
import jp.ac.example.virtualpetwatch.domain.PetSpecies;

/**
 * ペットの見た目の端末内の控え。開いた瞬間に、選んだ子を正しい姿で出すために持つ。
 *
 * <p>種類の正本は Firestore の pet/profile。「育った」と部屋の小物は一度見せたら戻さないので、ここで覚えておく。
 * アカウントごとに分ける（同じ端末で別の人がログインしても混ざらない）。
 */
final class PetStore {

    private static final String PREFS = "pet";
    private static final String KEY_SPECIES = "species_";
    private static final String KEY_GROWN = "grown_";
    private static final String KEY_EGG = "egg_";
    private static final String KEY_ITEMS = "items_";
    private static final String KEY_GROW_POINTS = "debug_grow_points";

    private final SharedPreferences prefs;
    private final String owner;

    /** @param uid 本人の uid。デモモードでは null */
    PetStore(Context context, String uid) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        owner = uid == null ? "demo" : uid;
    }

    /** まだ選んでいなければ null */
    PetSpecies species() {
        return PetSpecies.fromId(prefs.getString(KEY_SPECIES + owner, null));
    }

    void saveSpecies(PetSpecies species) {
        prefs.edit().putString(KEY_SPECIES + owner, species.getId()).apply();
    }

    /** まだ卵か。この端末で選んでから、最初のお世話をするまで（別の端末で開いたときは卵を出さない） */
    boolean egg() {
        return prefs.getBoolean(KEY_EGG + owner, false);
    }

    void layEgg() {
        prefs.edit().putBoolean(KEY_EGG + owner, true).apply();
    }

    /** 生まれた。「とりけす」でも卵には戻さない */
    void markHatched() {
        prefs.edit().remove(KEY_EGG + owner).apply();
    }

    /** 部屋に置いた小物の数。一度置いたら、「とりけす」で点が戻っても減らさない */
    int items() {
        return prefs.getInt(KEY_ITEMS + owner, 0);
    }

    void saveItems(int count) {
        prefs.edit().putInt(KEY_ITEMS + owner, count).apply();
    }

    boolean grown() {
        return prefs.getBoolean(KEY_GROWN + owner, false);
    }

    /** 進化する点数。デバッグ版だけ、デモ用に小さくできる（DebugPetReceiver） */
    int growPoints() {
        return prefs.getInt(KEY_GROW_POINTS, PetGrowth.GROW_POINTS);
    }

    void markGrown() {
        prefs.edit().putBoolean(KEY_GROWN + owner, true).apply();
    }
}
