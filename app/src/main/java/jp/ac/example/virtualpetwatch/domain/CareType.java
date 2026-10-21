package jp.ac.example.virtualpetwatch.domain;

/**
 * 高齢者が1タップで記録する行動の種別。
 *
 * {@link #id} は Firestore の {@code careEvents.type} と {@code routines/{id}} に
 * そのまま使う。Android 依存を持たないので JUnit で直接テストできる。
 *
 * <p>おくすり（medicine）は「本人が飲むとペットも元気のもとを飲む」という扱いで、
 * 服薬管理の代わりではない。家族には「お薬を飲んだと押した時刻」だけが伝わる。
 */
public enum CareType {
    WAKE("wake"),
    MEAL("meal"),
    WALK("walk"),
    SLEEP("sleep"),
    MEDICINE("medicine");

    private final String id;

    CareType(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /** Firestore の type 文字列から種別を返す。未知の値は null。 */
    public static CareType fromId(String id) {
        if (id == null) {
            return null;
        }
        for (CareType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }
}
