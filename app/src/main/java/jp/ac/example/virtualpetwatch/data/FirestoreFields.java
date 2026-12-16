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
    public static final String COL_DEVICES = "devices";
    public static final String COL_DAILY_SUMMARIES = "dailySummaries";
    public static final String COL_ROUTINES = "routines";
    public static final String COL_NOTIFICATIONS = "notifications";
    public static final String COL_USAGE = "usage";
    public static final String COL_PET = "pet";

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
    public static final String GROUP_UPDATED_AT = "updatedAt";

    // ── groups/{groupId}/members/{uid} ──
    public static final String MEMBER_ROLE = "role";
    public static final String MEMBER_IS_ADMIN = "isAdmin";
    public static final String MEMBER_DISPLAY_NAME = "displayName";
    public static final String MEMBER_JOINED_AT = "joinedAt";
    public static final String MEMBER_INVITE_CODE = "inviteCode";

    // ── groups/{groupId}/careEvents/{routineId}_{localDate} ──
    /** 時刻の枠の識別子（"meal", "meal_1" …。domain.SlotKey） */
    public static final String EVENT_ROUTINE_ID = "routineId";
    public static final String EVENT_TYPE = "type";
    public static final String EVENT_ACTOR_UID = "actorUid";
    public static final String EVENT_TRIGGER_SOURCE = "triggerSource";
    public static final String EVENT_OCCURRED_AT = "occurredAt";
    public static final String EVENT_CREATED_AT = "createdAt";
    public static final String EVENT_UPDATED_AT = "updatedAt";
    public static final String EVENT_SOURCE = "source";
    public static final String EVENT_LABEL = "label";
    public static final String EVENT_LOCAL_DATE = "localDate";
    /** occurredAt + 90 日。Firestore の TTL ポリシーで自動削除する（security.md §8） */
    public static final String EVENT_TTL_AT = "ttlAt";

    // ── invites/{code} ──
    public static final String INVITE_GROUP_ID = "groupId";
    public static final String INVITE_CREATED_BY = "createdBy";
    public static final String INVITE_ROLE = "role";
    public static final String INVITE_STATUS = "status";
    public static final String INVITE_EXPIRES_AT = "expiresAt";
    public static final String INVITE_CREATED_AT = "createdAt";
    public static final String INVITE_CLAIMED_BY = "claimedBy";
    public static final String INVITE_CLAIMED_AT = "claimedAt";

    // ── devices/{uid}_{installId} ──
    public static final String DEVICE_UID = "uid";
    public static final String DEVICE_GROUP_ID = "groupId";
    public static final String DEVICE_ROLE = "role";
    public static final String DEVICE_PLATFORM = "platform";
    public static final String DEVICE_APP_VERSION = "appVersion";
    public static final String DEVICE_FCM_TOKEN = "fcmToken";
    public static final String DEVICE_LAST_SEEN_AT = "lastSeenAt";
    public static final String DEVICE_UPDATED_AT = "updatedAt";

    // ── groups/{groupId}/dailySummaries/{localDate}（Functions が書く） ──
    public static final String SUMMARY_ITEMS = "items";
    public static final String SUMMARY_ITEM_TYPE = "type";
    public static final String SUMMARY_ITEM_ROUTINE_ID = "routineId";
    public static final String SUMMARY_ITEM_LABEL = "label";
    public static final String SUMMARY_ITEM_OCCURRED_AT = "occurredAt";
    public static final String SUMMARY_ITEM_SYNC_DELAY_SEC = "syncDelaySec";
    public static final String SUMMARY_ROUTINE_STATUS = "routineStatus";
    public static final String SUMMARY_PET_STATE = "petState";
    public static final String SUMMARY_DEVICE_SYNC = "deviceSync";
    public static final String SUMMARY_DEVICE_SYNC_SYNCED = "synced";
    public static final String SUMMARY_TIME_ZONE = "timeZone";
    public static final String SUMMARY_UPDATED_AT = "updatedAt";

    // ── groups/{groupId}/routines/{type}（家族が設定） ──
    public static final String ROUTINE_TYPE = "type";
    /** 時刻の枠の配列（1〜5 件。各要素は expectedTime / graceMinutes / enabled / promptEnabled） */
    public static final String ROUTINE_SLOTS = "slots";
    public static final String ROUTINE_EXPECTED_TIME = "expectedTime";
    public static final String ROUTINE_GRACE_MINUTES = "graceMinutes";
    public static final String ROUTINE_ENABLED = "enabled";
    public static final String ROUTINE_PROMPT_ENABLED = "promptEnabled";
    public static final String ROUTINE_UPDATED_BY = "updatedBy";
    public static final String ROUTINE_UPDATED_AT = "updatedAt";

    // ── groups/{groupId}/notifications/{dedupeKey}（Functions が書く） ──
    public static final String NOTIFICATION_KIND = "kind";
    public static final String NOTIFICATION_ROUTINE_ID = "routineId";
    public static final String NOTIFICATION_LOCAL_DATE = "localDate";
    public static final String NOTIFICATION_MESSAGE = "message";
    public static final String NOTIFICATION_STATE = "state";
    public static final String NOTIFICATION_CREATED_AT = "createdAt";

    // ── groups/{groupId}/pet/profile（本人が選ぶ）と pet/growth（Functions が書く） ──
    public static final String DOC_PET_PROFILE = "profile";
    public static final String DOC_PET_GROWTH = "growth";
    public static final String PET_SPECIES = "species";
    public static final String PET_POINTS = "points";
    public static final String PET_UPDATED_AT = "updatedAt";

    // ── groups/{groupId}/usage/{localDate}_{uid}（評価ログ。加算のみ） ──
    public static final String USAGE_UID = "uid";
    public static final String USAGE_LOCAL_DATE = "localDate";
    public static final String USAGE_APP_OPENS = "appOpens";
    public static final String USAGE_TIMELINE_VIEWS = "timelineViews";
    public static final String USAGE_PROMPTS_SHOWN = "promptsShown";
    public static final String USAGE_PROMPTS_TAPPED = "promptsTapped";
    public static final String USAGE_UPDATED_AT = "updatedAt";

    // ── 値 ──
    public static final String ROLE_ELDER = "elder";
    public static final String ROLE_FAMILY = "family";
    public static final String TRIGGER_SPONTANEOUS = "spontaneous";
    public static final String TRIGGER_PET_PROMPT = "pet_prompt";
    public static final String PLATFORM_ANDROID = "android";
    public static final String SOURCE_ELDER_APP = "elder_app";
    public static final String INVITE_STATUS_ACTIVE = "active";
    public static final String INVITE_STATUS_CLAIMED = "claimed";
    /**
     * careEvents / notifications の保存日数（TTL）。
     * functions/src/routineChecker.ts の RETENTION_DAYS、firestore.rules の上限（91 日）、
     * docs/security.md §8 と同時に変えること。
     */
    public static final int RETENTION_DAYS = 90;
}
