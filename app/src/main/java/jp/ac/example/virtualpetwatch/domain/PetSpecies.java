package jp.ac.example.virtualpetwatch.domain;

/**
 * 本人が選ぶペットの種類（6 種。班の決定 2026-12-16）。
 * id は Firestore の pet/profile.species。firestore.rules の一覧と必ず一致させる。
 */
public enum PetSpecies {
    MOCHINOSUKE("mochinosuke"),
    CHANOMARU("chanomaru"),
    YUZUPI("yuzupi"),
    KINAKOTA("kinakota"),
    SHIZUPO("shizupo"),
    HANAMOKO("hanamoko");

    /** まだ選んでいない・読めないときに見せる子（前の版の「ポチ」と同じ犬） */
    public static final PetSpecies DEFAULT = KINAKOTA;

    private final String id;

    PetSpecies(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /** 知らない id・null なら null */
    public static PetSpecies fromId(String id) {
        for (PetSpecies species : values()) {
            if (species.id.equals(id)) {
                return species;
            }
        }
        return null;
    }
}
