package jp.ac.example.virtualpetwatch.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.Duration;
import java.time.Instant;

public class SyncStatusTest {

    private final Instant now = Instant.parse("2026-09-02T12:00:00Z");

    @Test
    public void elderShowsPendingWhileWritesAreQueued() {
        assertEquals(SyncStatus.PENDING, SyncStatus.forElder(true));
        assertEquals(SyncStatus.SYNCED, SyncStatus.forElder(false));
    }

    @Test
    public void familySeesSyncedWithinThreshold() {
        assertEquals(SyncStatus.SYNCED, SyncStatus.forFamily(now.minus(Duration.ofHours(5)), now));
        assertEquals("閾値ちょうどは同期済み", SyncStatus.SYNCED,
                SyncStatus.forFamily(now.minus(Duration.ofHours(6)), now));
    }

    @Test
    public void familySeesUnknownAfterThreshold() {
        assertEquals(SyncStatus.UNKNOWN, SyncStatus.forFamily(now.minus(Duration.ofHours(6).plusSeconds(1)), now));
    }

    @Test
    public void familySeesUnknownWhenNeverSeen() {
        assertEquals(SyncStatus.UNKNOWN, SyncStatus.forFamily(null, now));
    }

    @Test
    public void customThreshold() {
        assertEquals(SyncStatus.UNKNOWN,
                SyncStatus.forFamily(now.minus(Duration.ofMinutes(31)), now, Duration.ofMinutes(30)));
    }
}
