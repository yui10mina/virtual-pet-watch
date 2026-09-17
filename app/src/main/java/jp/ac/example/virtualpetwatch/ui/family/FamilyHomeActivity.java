package jp.ac.example.virtualpetwatch.ui.family;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.messaging.FirebaseMessaging;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.SummaryRepository;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 家族モードのホーム。当日の dailySummaries を購読し、事実ベースのタイムラインを表示する。
 *
 * 見せるもの: 「7:45 起きたよ」のような当日の事実、同期状態（端末と連絡が取れているか）、
 * 確認待ちの予定。見せないもの: 生の careEvents、健康の推測。
 */
public class FamilyHomeActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
    private static final long LATE_SYNC_AFTER_SEC = 10 * 60;

    private TextView dateText;
    private TextView syncChip;
    private TextView pendingChip;
    private LinearLayout timelineContainer;
    private TextView emptyText;

    private GroupRepository groupRepository;
    private SummaryRepository summaryRepository;
    private DeviceRepository deviceRepository;
    private UsageLogRepository usageLogRepository;
    private ListenerRegistration summaryListener;
    private String groupId;
    /** この onStart で当日のタイムラインを一度表示したか（閲覧数は前面に出すごとに 1 回） */
    private boolean timelineViewLogged = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_family_home);

        AuthRepository auth = AuthRepository.create(this);
        groupRepository = GroupRepository.create(this);
        summaryRepository = SummaryRepository.create(this);
        deviceRepository = DeviceRepository.create(this);
        usageLogRepository = UsageLogRepository.create(this);

        TextView accountStatus = findViewById(R.id.account_status);
        dateText = findViewById(R.id.date_text);
        syncChip = findViewById(R.id.sync_chip);
        pendingChip = findViewById(R.id.pending_chip);
        timelineContainer = findViewById(R.id.timeline_container);
        emptyText = findViewById(R.id.empty_text);

        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        accountStatus.setText(user == null
                ? getString(R.string.status_not_logged_in)
                : getString(R.string.status_logged_in, user.getEmail()));
        dateText.setText(LocalDate.now().format(DATE_FORMAT));

        findViewById(R.id.routine_button).setOnClickListener(view ->
                startActivity(new Intent(this, RoutineSettingsActivity.class)));
        findViewById(R.id.notifications_button).setOnClickListener(view ->
                startActivity(new Intent(this, NotificationsActivity.class)));
        findViewById(R.id.disclaimer_text).setOnClickListener(view ->
                startActivity(new Intent(this, ConsentActivity.class)
                        .putExtra(ConsentActivity.EXTRA_READ_ONLY, true)));
        findViewById(R.id.logout_button).setOnClickListener(view -> {
            if (auth != null) {
                auth.signOut();
            }
            AppRouter.routeAndFinish(this);
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        timelineViewLogged = false;
        if (groupRepository == null || summaryRepository == null) {
            return;
        }
        if (groupId != null) {
            heartbeat();
            subscribe();
            return;
        }
        groupRepository.loadMembership()
                .addOnSuccessListener(this, membership -> {
                    if (membership == null || membership.getGroupId() == null) {
                        emptyText.setText(R.string.family_no_group);
                        emptyText.setVisibility(View.VISIBLE);
                        return;
                    }
                    groupId = membership.getGroupId();
                    heartbeat();
                    subscribe();
                })
                .addOnFailureListener(this, error -> {
                    emptyText.setText(R.string.family_load_failed);
                    emptyText.setVisibility(View.VISIBLE);
                });
    }

    @Override
    protected void onStop() {
        if (summaryListener != null) {
            summaryListener.remove();
            summaryListener = null;
        }
        super.onStop();
    }

    /** 前面に戻るたびに lastSeenAt と FCM トークンを更新する（確認通知の宛先になる）。 */
    private void heartbeat() {
        if (usageLogRepository != null && groupId != null) {
            usageLogRepository.appOpened(groupId);
        }
        if (deviceRepository == null || groupId == null) {
            return;
        }
        deviceRepository.touch(groupId, FirestoreFields.ROLE_FAMILY);
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(this, token -> {
            if (token != null && !token.isEmpty()) {
                deviceRepository.updateToken(token);
            }
        });
    }

    private void subscribe() {
        if (summaryListener != null) {
            return;
        }
        summaryListener = summaryRepository.listenToday(groupId, new SummaryRepository.Listener() {
            @Override
            public void onChanged(SummaryRepository.DailySummary summary, String localDate) {
                render(summary);
            }

            @Override
            public void onError(Exception error) {
                // 古い行とエラー表示が混在しないように消してから出す
                timelineContainer.removeAllViews();
                syncChip.setVisibility(View.GONE);
                pendingChip.setVisibility(View.GONE);
                emptyText.setText(R.string.family_load_failed);
                emptyText.setVisibility(View.VISIBLE);
            }
        });
    }

    private void render(SummaryRepository.DailySummary summary) {
        timelineContainer.removeAllViews();

        if (summary == null) {
            // 今日はまだ記録がない（要約ドキュメント自体が無い）
            syncChip.setVisibility(View.GONE);
            pendingChip.setVisibility(View.GONE);
            emptyText.setText(R.string.family_no_records_yet);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        if (!timelineViewLogged && usageLogRepository != null) {
            timelineViewLogged = true;
            usageLogRepository.timelineViewed(groupId);
        }

        syncChip.setVisibility(View.VISIBLE);
        if (summary.deviceSynced) {
            syncChip.setText(R.string.family_sync_ok);
            syncChip.setBackgroundResource(R.drawable.bg_chip_ok);
        } else {
            syncChip.setText(R.string.family_sync_unknown);
            syncChip.setBackgroundResource(R.drawable.bg_chip_warn);
        }

        int unconfirmed = summary.unconfirmedCount();
        if (unconfirmed > 0) {
            pendingChip.setText(getResources().getQuantityString(
                    R.plurals.family_unconfirmed, unconfirmed, unconfirmed));
            pendingChip.setVisibility(View.VISIBLE);
        } else {
            pendingChip.setVisibility(View.GONE);
        }

        if (summary.items.isEmpty()) {
            emptyText.setText(R.string.family_no_records_yet);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }
        emptyText.setVisibility(View.GONE);

        // 本人側（グループ）のタイムゾーンで表示する。家族が別の地域にいてもずれない
        ZoneId zone = zoneOf(summary.timeZone);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (SummaryRepository.Item item : summary.items) {
            View row = inflater.inflate(R.layout.item_timeline_row, timelineContainer, false);
            TextView time = row.findViewById(R.id.row_time);
            TextView text = row.findViewById(R.id.row_text);
            TextView note = row.findViewById(R.id.row_note);
            time.setText(item.occurredAt.toDate().toInstant()
                    .atZone(zone).toLocalTime().format(TIME_FORMAT));
            text.setText(phraseFor(item.type));
            if (item.syncDelaySec >= LATE_SYNC_AFTER_SEC) {
                note.setText(R.string.family_item_late_sync);
                note.setVisibility(View.VISIBLE);
            } else {
                note.setVisibility(View.GONE);
            }
            timelineContainer.addView(row);
        }
    }

    private static ZoneId zoneOf(String timeZone) {
        if (timeZone == null) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(timeZone);
        } catch (java.time.DateTimeException e) {
            return ZoneId.systemDefault();
        }
    }

    /** 事実を穏やかな一文にする。健康や安否の語は使わない。 */
    private String phraseFor(CareType type) {
        switch (type) {
            case WAKE:
                return getString(R.string.family_phrase_wake);
            case MEAL:
                return getString(R.string.family_phrase_meal);
            case WALK:
                return getString(R.string.family_phrase_walk);
            case SLEEP:
            default:
                return getString(R.string.family_phrase_sleep);
        }
    }
}
