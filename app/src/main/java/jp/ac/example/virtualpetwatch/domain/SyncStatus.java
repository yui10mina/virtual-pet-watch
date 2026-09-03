package jp.ac.example.virtualpetwatch.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * 同期状態の表示。通信の遅れを健康上の異常と混同しないための 3 状態。
 *
 * 高齢者画面: {@link #SYNCED}（同期済み）/ {@link #PENDING}（送信待ち）
 * 家族画面:   {@link #SYNCED} / {@link #UNKNOWN}（端末と一定時間連絡が取れていない）
 */
public enum SyncStatus {
    SYNCED,
    PENDING,
    UNKNOWN;

    /** 未同期とみなす既定の閾値（決定待ち。案: 6 時間）。 */
    public static final Duration DEFAULT_UNREACHABLE_AFTER = Duration.ofHours(6);

    /** 高齢者端末: Firestore に未送信の書き込みが残っていれば送信待ち。 */
    public static SyncStatus forElder(boolean hasPendingWrites) {
        return hasPendingWrites ? PENDING : SYNCED;
    }

    /** 家族端末: 高齢者端末の最終確認時刻が閾値より古ければ未同期。 */
    public static SyncStatus forFamily(Instant lastSeenAt, Instant now, Duration unreachableAfter) {
        if (lastSeenAt == null) {
            return UNKNOWN;
        }
        Duration silence = Duration.between(lastSeenAt, now);
        return silence.compareTo(unreachableAfter) > 0 ? UNKNOWN : SYNCED;
    }

    public static SyncStatus forFamily(Instant lastSeenAt, Instant now) {
        return forFamily(lastSeenAt, now, DEFAULT_UNREACHABLE_AFTER);
    }
}
