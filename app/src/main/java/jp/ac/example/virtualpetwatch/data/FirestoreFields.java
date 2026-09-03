package jp.ac.example.virtualpetwatch.data;

/**
 * Firestore のコレクション名・フィールド名。
 *
 * firestore.rules と functions/ の綴りと必ず一致させる。文字列を Activity や
 * Repository に直接書かず、ここだけを参照する。
 */
public final class FirestoreFields {

    private FirestoreFields() {
    }

    // ── コレクション ──
    public static final String COL_USERS = "users";
    public static final String COL_GROUPS = "groups";
    public static final String COL_MEMBERS = "members";
    public static final String COL_CARE_EVENTS = "careEvents";
    public static final String COL_INVITES = "invites";

    // ── users/{uid} ──
    public static final String USER_ROLE = "role";
    public static final String USER_GROUP_ID = "groupId";
    public static final String USER_DISPLAY_NAME = "displayName";
    public static final String USER_INVITE_CODE = "inviteCode";
    public static final String USER_UPDATED_AT = "updatedAt";

    // ── groups/{groupId} ──
    public static final String GROUP_NAME = "name";
    public static final String GROUP_TIMEZONE = "timezone";
    public static final String GROUP_CREATED_AT = "createdAt";

    // ── groups/{groupId}/members/{uid} ──
    public static final String MEMBER_ROLE = "role";
    public static final String MEMBER_IS_ADMIN = "isAdmin";
    public static final String MEMBER_DISPLAY_NAME = "displayName";
    public static final String MEMBER_JOINED_AT = "joinedAt";
    public static final String MEMBER_INVITE_CODE = "inviteCode";

    // ── groups/{groupId}/careEvents/{type}_{localDate} ──
    public static final String EVENT_ROUTINE_ID = "routineId";
    public static final String EVENT_TYPE = "type";
    public static final String EVENT_ACTOR_UID = "actorUid";
    public static final String EVENT_TRIGGER_SOURCE = "triggerSource";
    public static final String EVENT_OCCURRED_AT = "occurredAt";
    public static final String EVENT_CREATED_AT = "createdAt";
    public static final String EVENT_SYNCED_AT = "syncedAt";
    public static final String EVENT_SYNC_STATE = "syncState";
    public static final String EVENT_SOURCE = "source";
    public static final String EVENT_LABEL = "label";
    public static final String EVENT_LOCAL_DATE = "localDate";

    // ── invites/{code} ──
    public static final String INVITE_GROUP_ID = "groupId";
    public static final String INVITE_CREATED_BY = "createdBy";
    public static final String INVITE_ROLE = "role";
    public static final String INVITE_STATUS = "status";
    public static final String INVITE_EXPIRES_AT = "expiresAt";
    public static final String INVITE_CREATED_AT = "createdAt";
    public static final String INVITE_CLAIMED_BY = "claimedBy";
    public static final String INVITE_CLAIMED_AT = "claimedAt";

    // ── 値 ──
    public static final String ROLE_ELDER = "elder";
    public static final String ROLE_FAMILY = "family";
    public static final String TRIGGER_SPONTANEOUS = "spontaneous";
    public static final String SYNC_STATE_SYNCED = "synced";
    public static final String SOURCE_ELDER_APP = "elder_app";
    public static final String INVITE_STATUS_ACTIVE = "active";
    public static final String INVITE_STATUS_CLAIMED = "claimed";
}
