package jp.ac.example.virtualpetwatch.ui.family;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.messaging.FirebaseMessaging;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.NotificationRepository;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.data.SummaryRepository;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 家族モードのホーム（docs/ui-proposal §6）。
 *
 * 見せるもの: 「きょうの様子」（記録の件数と最後の時刻、同期済み／未同期、確認待ち）、
 * 「きょうの記録」（本人の記録を時刻順に、予定の行も含めた縦のタイムライン）。
 * 見せないもの: 生の careEvents、健康や安否の推測。未同期（通信の話）と未確認（記録が無い話）は
 * 文字・アイコン・色で区別する。
 *
 * 購読は 3 つ: dailySummaries（Functions が計算した事実）、routines（予定の行の時刻）、
 * notifications（未読バッジと「お知らせ済み」の注記）。
 */
public class FamilyHomeActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
    private static final long LATE_SYNC_AFTER_SEC = 10 * 60;
    private static final CareType[] ORDER = {CareType.WAKE, CareType.MEAL, CareType.WALK, CareType.SLEEP};

    private TextView dateText;
    private TextView summaryHeadline;
    private TextView syncChip;
    private TextView pendingChip;
    private TextView emptyText;
    private TextView timelineEmpty;
    private TextView notificationsBadge;
    private LinearLayout timelineContainer;

    private GroupRepository groupRepository;
    private SummaryRepository summaryRepository;
    private RoutineRepository routineRepository;
    private NotificationRepository notificationRepository;
    private DeviceRepository deviceRepository;
    private UsageLogRepository usageLogRepository;
    private ListenerRegistration summaryListener;
    private ListenerRegistration routineListener;
    private ListenerRegistration notificationListener;
    private String groupId;
    /** この onStart で当日のタイムラインを一度表示したか（閲覧数は前面に出すごとに 1 回） */
    private boolean timelineViewLogged = false;

    /** 最新の購読結果。どれかが変わるたびに render() で描き直す */
    private SummaryRepository.DailySummary summary;
    private boolean summaryLoaded = false;
    private Map<CareType, RoutineSchedule> routines = defaultRoutines();
    private List<NotificationRepository.Item> notifications = Collections.emptyList();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_family_home);

        groupRepository = GroupRepository.create(this);
        summaryRepository = SummaryRepository.create(this);
        routineRepository = RoutineRepository.create(this);
        notificationRepository = NotificationRepository.create(this);
        deviceRepository = DeviceRepository.create(this);
        usageLogRepository = UsageLogRepository.create(this);

        dateText = findViewById(R.id.date_text);
        summaryHeadline = findViewById(R.id.summary_headline);
        syncChip = findViewById(R.id.sync_chip);
        pendingChip = findViewById(R.id.pending_chip);
        emptyText = findViewById(R.id.empty_text);
        timelineEmpty = findViewById(R.id.timeline_empty);
        notificationsBadge = findViewById(R.id.notifications_badge);
        timelineContainer = findViewById(R.id.timeline_container);
        dateText.setText(LocalDate.now().format(DATE_FORMAT));

        findViewById(R.id.routine_button).setOnClickListener(view ->
                startActivity(new Intent(this, RoutineSettingsActivity.class)));
        findViewById(R.id.notifications_button).setOnClickListener(view ->
                startActivity(new Intent(this, NotificationsActivity.class)));
        // 説明（読み取り専用）。ログアウトはその一番下にある
        findViewById(R.id.disclaimer_text).setOnClickListener(view ->
                startActivity(new Intent(this, ConsentActivity.class)
                        .putExtra(ConsentActivity.EXTRA_READ_ONLY, true)
                        .putExtra(ConsentActivity.EXTRA_FAMILY_TOOLS, true)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        timelineViewLogged = false;
        dateText.setText(LocalDate.now().format(DATE_FORMAT));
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
    protected void onResume() {
        super.onResume();
        // お知らせ画面から戻ったとき、未読バッジを消す
        renderBadge();
    }

    @Override
    protected void onStop() {
        for (ListenerRegistration r : new ListenerRegistration[]{summaryListener, routineListener, notificationListener}) {
            if (r != null) {
                r.remove();
            }
        }
        summaryListener = null;
        routineListener = null;
        notificationListener = null;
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
        if (summaryListener == null) {
            summaryListener = summaryRepository.listenToday(groupId, new SummaryRepository.Listener() {
                @Override
                public void onChanged(SummaryRepository.DailySummary value, String localDate) {
                    summary = value;
                    summaryLoaded = true;
                    emptyText.setVisibility(View.GONE);
                    render();
                }

                @Override
                public void onError(Exception error) {
                    timelineContainer.removeAllViews();
                    syncChip.setVisibility(View.GONE);
                    pendingChip.setVisibility(View.GONE);
                    emptyText.setText(R.string.family_load_failed);
                    emptyText.setVisibility(View.VISIBLE);
                }
            });
        }
        if (routineListener == null && routineRepository != null) {
            routineListener = routineRepository.listen(groupId, new RoutineRepository.Listener() {
                @Override
                public void onChanged(Map<CareType, RoutineSchedule> value) {
                    routines = new EnumMap<>(defaultRoutines());
                    routines.putAll(value);
                    render();
                }

                @Override
                public void onError(Exception error) {
                    // 既定値のまま続行する
                }
            });
        }
        if (notificationListener == null && notificationRepository != null) {
            notificationListener = notificationRepository.listenRecent(groupId, new NotificationRepository.Listener() {
                @Override
                public void onChanged(List<NotificationRepository.Item> items) {
                    notifications = items;
                    renderBadge();
                    render();
                }

                @Override
                public void onError(Exception error) {
                    // バッジと注記が出ないだけなので続行する
                }
            });
        }
    }

    // ── 描画 ──

    private void render() {
        if (!summaryLoaded) {
            return;
        }
        if (!timelineViewLogged && usageLogRepository != null && summary != null) {
            timelineViewLogged = true;
            usageLogRepository.timelineViewed(groupId);
        }

        ZoneId zone = summary == null ? ZoneId.systemDefault() : zoneOf(summary.timeZone);
        List<SummaryRepository.Item> items = summary == null ? Collections.emptyList() : summary.items;
        Map<CareType, SummaryRepository.Item> byType = new EnumMap<>(CareType.class);
        for (SummaryRepository.Item item : items) {
            byType.put(item.type, item);
        }

        renderSummaryCard(items, zone);
        renderTimeline(byType, zone);
    }

    /** 「きょうの様子」: 記録の件数と最後の時刻、同期のチップ、確認待ちのチップ。 */
    private void renderSummaryCard(List<SummaryRepository.Item> items, ZoneId zone) {
        if (items.isEmpty()) {
            summaryHeadline.setText(R.string.family_summary_none);
        } else {
            String last = null;
            for (SummaryRepository.Item item : items) {
                String at = timeOf(item, zone);
                if (last == null || minutesOf(at) > minutesOf(last)) {
                    last = at;
                }
            }
            summaryHeadline.setText(getString(R.string.family_summary_format, items.size(), last));
        }

        if (summary == null) {
            syncChip.setVisibility(View.GONE);
            pendingChip.setVisibility(View.GONE);
            return;
        }
        syncChip.setVisibility(View.VISIBLE);
        syncChip.setText(summary.deviceSynced ? R.string.family_sync_ok : R.string.family_sync_unknown);
        syncChip.setBackgroundResource(summary.deviceSynced ? R.drawable.bg_chip_ok : R.drawable.bg_chip_warn);
        syncChip.setCompoundDrawablesRelativeWithIntrinsicBounds(
                summary.deviceSynced ? R.drawable.ic_check : R.drawable.ic_clock, 0, 0, 0);
        syncChip.setCompoundDrawableTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                summary.deviceSynced ? R.color.sync_ok_ink : R.color.warn_ink)));

        int unconfirmed = summary.unconfirmedCount();
        if (unconfirmed > 0) {
            pendingChip.setText(getResources().getQuantityString(R.plurals.family_unconfirmed, unconfirmed, unconfirmed));
            pendingChip.setVisibility(View.VISIBLE);
        } else {
            pendingChip.setVisibility(View.GONE);
        }
    }

    /** 「きょうの記録」: 記録済みと予定を時刻順に 1 本のタイムラインで。 */
    private void renderTimeline(Map<CareType, SummaryRepository.Item> byType, ZoneId zone) {
        timelineContainer.removeAllViews();
        List<Row> rows = new ArrayList<>();
        LocalTime now = LocalTime.now();
        Set<String> notified = notifiedRoutineIdsToday();

        for (CareType type : ORDER) {
            SummaryRepository.Item item = byType.get(type);
            RoutineSchedule routine = routines.get(type);
            if (item != null) {
                Row row = new Row(type, Row.Kind.DONE, timeOf(item, zone), getString(phraseFor(type)));
                if (item.syncDelaySec >= LATE_SYNC_AFTER_SEC) {
                    String synced = item.occurredAt.toDate().toInstant().plusSeconds(item.syncDelaySec)
                            .atZone(zone).toLocalTime().format(TIME_FORMAT);
                    row.note = getString(R.string.family_note_late_sync, row.time, synced);
                }
                rows.add(row);
                continue;
            }
            if (routine == null || !routine.isEnabled()) {
                continue;
            }
            SummaryRepository.RoutineStatus status = summary == null ? null : summary.routineStatus.get(type);
            boolean unconfirmed = status == SummaryRepository.RoutineStatus.UNCONFIRMED
                    || (status == null && routine.isOverdue(now));
            if (status == SummaryRepository.RoutineStatus.DISABLED) {
                continue;
            }
            Row row = new Row(type, unconfirmed ? Row.Kind.UNCONFIRMED : Row.Kind.WAITING,
                    routine.expectedTimeText(), getString(R.string.family_planned_format, getString(labelFor(type))));
            if (unconfirmed) {
                row.note = getString(notified.contains(type.getId())
                        ? R.string.family_note_unconfirmed_notified
                        : R.string.family_note_unconfirmed_waiting, routine.getGraceMinutes());
            } else if (now.isBefore(routine.getExpectedTime())) {
                row.note = getString(R.string.family_note_planned_later);
            } else {
                row.note = getString(R.string.family_note_planned_grace, routine.deadline().format(TIME_FORMAT));
            }
            rows.add(row);
        }
        rows.sort((a, b) -> Integer.compare(minutesOf(a.time), minutesOf(b.time)));

        timelineEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < rows.size(); i++) {
            timelineContainer.addView(bindRow(inflater.inflate(R.layout.item_timeline_row, timelineContainer, false),
                    rows.get(i), i == 0, i == rows.size() - 1));
        }
    }

    private View bindRow(View view, Row row, boolean first, boolean last) {
        TextView time = view.findViewById(R.id.row_time);
        ImageView circle = view.findViewById(R.id.row_circle);
        TextView text = view.findViewById(R.id.row_text);
        TextView note = view.findViewById(R.id.row_note);
        view.findViewById(R.id.line_top).setVisibility(first ? View.INVISIBLE : View.VISIBLE);
        view.findViewById(R.id.line_bottom).setVisibility(last ? View.INVISIBLE : View.VISIBLE);

        time.setText(row.time);
        text.setText(row.text);
        circle.setImageResource(iconFor(row.type));
        @ColorRes int ink;
        switch (row.kind) {
            case DONE:
                ink = R.color.ink;
                circle.setBackgroundResource(R.drawable.bg_timeline_done);
                if (circle.getBackground() instanceof GradientDrawable) {
                    ((GradientDrawable) circle.getBackground().mutate())
                            .setColor(ContextCompat.getColor(this, tintFor(row.type)));
                }
                time.setTextColor(ContextCompat.getColor(this, R.color.ink));
                text.setTextColor(ContextCompat.getColor(this, R.color.ink));
                note.setTextColor(ContextCompat.getColor(this, R.color.muted));
                break;
            case UNCONFIRMED:
                ink = R.color.warn_ink;
                circle.setBackgroundResource(R.drawable.bg_timeline_unconfirmed);
                time.setTextColor(ContextCompat.getColor(this, R.color.muted));
                text.setTextColor(ContextCompat.getColor(this, R.color.ink));
                note.setTextColor(ContextCompat.getColor(this, R.color.warn_ink));
                break;
            case WAITING:
            default:
                ink = R.color.planned_ink;
                circle.setBackgroundResource(R.drawable.bg_timeline_waiting);
                time.setTextColor(ContextCompat.getColor(this, R.color.planned_ink));
                text.setTextColor(ContextCompat.getColor(this, R.color.planned_ink));
                note.setTextColor(ContextCompat.getColor(this, R.color.planned_ink));
                break;
        }
        circle.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, ink)));
        note.setText(row.note == null ? "" : row.note);
        note.setVisibility(row.note == null ? View.GONE : View.VISIBLE);
        return view;
    }

    /** 未読のお知らせの数。お知らせ画面を開いた時刻より新しいものを数える。 */
    private void renderBadge() {
        long seenAt = NotificationsActivity.seenAtMillis(this);
        int unread = 0;
        for (NotificationRepository.Item item : notifications) {
            if (item.createdAt != null && item.createdAt.toDate().getTime() > seenAt) {
                unread++;
            }
        }
        notificationsBadge.setText(String.valueOf(unread));
        notificationsBadge.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.notifications_button).setContentDescription(unread > 0
                ? getString(R.string.notifications_unread_description, unread)
                : getString(R.string.action_notifications));
    }

    /** 今日すでに確認のお知らせを送った予定（routineId）。注記「お知らせ済み」に使う */
    private Set<String> notifiedRoutineIdsToday() {
        Set<String> ids = new HashSet<>();
        String today = summary == null ? LocalDate.now().toString() : summary.localDate;
        for (NotificationRepository.Item item : notifications) {
            if (today.equals(item.localDate) && item.routineId != null
                    && ("sent".equals(item.state) || "resolved".equals(item.state))) {
                ids.add(item.routineId);
            }
        }
        return ids;
    }

    // ── 補助 ──

    private static final class Row {
        enum Kind { DONE, UNCONFIRMED, WAITING }

        final CareType type;
        final Kind kind;
        final String time;
        final String text;
        String note;

        Row(CareType type, Kind kind, String time, String text) {
            this.type = type;
            this.kind = kind;
            this.time = time;
            this.text = text;
        }
    }

    private static Map<CareType, RoutineSchedule> defaultRoutines() {
        Map<CareType, RoutineSchedule> map = new EnumMap<>(CareType.class);
        for (CareType type : CareType.values()) {
            map.put(type, RoutineSchedule.defaultFor(type));
        }
        return map;
    }

    private static String timeOf(SummaryRepository.Item item, ZoneId zone) {
        return item.occurredAt.toDate().toInstant().atZone(zone).toLocalTime().format(TIME_FORMAT);
    }

    private static int minutesOf(String hhmm) {
        if (hhmm == null) {
            return Integer.MAX_VALUE;
        }
        String[] parts = hhmm.split(":");
        try {
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (RuntimeException e) {
            return Integer.MAX_VALUE;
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
    private static int phraseFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.family_phrase_wake;
            case MEAL:
                return R.string.family_phrase_meal;
            case WALK:
                return R.string.family_phrase_walk;
            case SLEEP:
            default:
                return R.string.family_phrase_sleep;
        }
    }

    private static int labelFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.family_label_wake;
            case MEAL:
                return R.string.care_meal;
            case WALK:
                return R.string.care_walk;
            case SLEEP:
            default:
                return R.string.care_sleep;
        }
    }

    private static @DrawableRes int iconFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.drawable.ic_sun;
            case MEAL:
                return R.drawable.ic_bowl;
            case WALK:
                return R.drawable.ic_paw;
            case SLEEP:
            default:
                return R.drawable.ic_moon;
        }
    }

    private static @ColorRes int tintFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.color.tint_wake;
            case MEAL:
                return R.color.tint_meal;
            case WALK:
                return R.color.tint_walk;
            case SLEEP:
            default:
                return R.color.tint_sleep;
        }
    }
}
