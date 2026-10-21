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
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.ui.common.CareTypeUi;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 家族モードのホーム（docs/ui-proposal §6）。
 *
 * 見せるもの: 「きょうの様子」（記録の件数と最後の時刻、同期済み／未同期、確認待ち）、
 * 「きょうの記録」（本人の記録を時刻順に、予定の行も含めた縦のタイムライン。予定は時刻の枠ごとに 1 行）。
 * 見せないもの: 生の careEvents、健康や安否の推測。未同期（通信の話）と未確認（記録が無い話）は
 * 文字・アイコン・色で区別する。お薬は「押した時刻」だけで、飲み忘れの判定はしない。
 *
 * 購読は 3 つ: dailySummaries（Functions が計算した事実）、routines（予定の行の時刻）、
 * notifications（未読バッジと「お知らせ済み」の注記）。
 */
public class FamilyHomeActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
    private static final long LATE_SYNC_AFTER_SEC = 10 * 60;
    private static final CareType[] ORDER = {CareType.WAKE, CareType.MEAL, CareType.MEDICINE, CareType.WALK, CareType.SLEEP};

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
    private Routines routines = Routines.defaults();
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
                public void onChanged(Routines value) {
                    routines = value;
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
        renderSummaryCard(items, zone);
        renderTimeline(items, zone);
    }

    /** 「きょうの様子」: 記録の件数と最後の時刻、同期のチップ、確認待ちのチップ。 */
    private void renderSummaryCard(List<SummaryRepository.Item> items, ZoneId zone) {
        if (items.isEmpty()) {
            summaryHeadline.setText(R.string.family_summary_none);
        } else {
            String last = null;
            for (SummaryRepository.Item item : items) {
                String at = timeOf(item, zone);
                if (last == null || CareTypeUi.minutesOf(at) > CareTypeUi.minutesOf(last)) {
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

    /** 「きょうの記録」: 記録済みと予定（時刻の枠ごと）を時刻順に 1 本のタイムラインで。 */
    private void renderTimeline(List<SummaryRepository.Item> items, ZoneId zone) {
        timelineContainer.removeAllViews();
        List<Row> rows = new ArrayList<>();
        // 予定の時刻は本人側（グループ）のタイムゾーンの値なので、「いま」も同じタイムゾーンで比べる
        LocalTime now = LocalTime.now(zone);
        Set<String> notified = notifiedRoutineIdsToday();

        // 記録は枠の識別子で引く。設定から消えた枠の記録も捨てずに行にする
        Map<String, SummaryRepository.Item> bySlot = new LinkedHashMap<>();
        for (SummaryRepository.Item item : items) {
            bySlot.put(item.routineId, item);
        }

        for (CareType type : ORDER) {
            for (RoutineSchedule slot : routines.slotsOf(type)) {
                SummaryRepository.Item item = bySlot.remove(slot.slotKey());
                if (item != null) {
                    rows.add(doneRow(item, zone));
                    continue;
                }
                if (!slot.isEnabled()) {
                    continue;
                }
                SummaryRepository.RoutineStatus status = summary == null ? null : summary.routineStatus.get(slot.slotKey());
                if (status == SummaryRepository.RoutineStatus.DISABLED) {
                    continue;
                }
                boolean unconfirmed = status == SummaryRepository.RoutineStatus.UNCONFIRMED
                        || (status == null && slot.isOverdue(now));
                Row row = new Row(type, unconfirmed ? Row.Kind.UNCONFIRMED : Row.Kind.WAITING,
                        slot.expectedTimeText(), getString(R.string.family_planned_format, getString(labelFor(type))));
                if (unconfirmed) {
                    row.note = getString(notified.contains(slot.slotKey())
                            ? R.string.family_note_unconfirmed_notified
                            : R.string.family_note_unconfirmed_waiting, slot.getGraceMinutes());
                } else if (now.isBefore(slot.getExpectedTime())) {
                    row.note = getString(R.string.family_note_planned_later);
                } else if (slot.isOverdue(now)) {
                    // サーバーの確認は 15 分ごと。待つ時間を過ぎてから次の確認までのあいだ
                    row.note = getString(R.string.family_note_planned_soon);
                } else {
                    row.note = getString(R.string.family_note_planned_grace, slot.deadline().format(TIME_FORMAT));
                }
                rows.add(row);
            }
        }
        for (SummaryRepository.Item item : bySlot.values()) {
            rows.add(doneRow(item, zone));
        }
        rows.sort((a, b) -> Integer.compare(CareTypeUi.minutesOf(a.time), CareTypeUi.minutesOf(b.time)));

        timelineEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < rows.size(); i++) {
            timelineContainer.addView(bindRow(inflater.inflate(R.layout.item_timeline_row, timelineContainer, false),
                    rows.get(i), i == 0, i == rows.size() - 1));
        }
    }

    private Row doneRow(SummaryRepository.Item item, ZoneId zone) {
        Row row = new Row(item.type, Row.Kind.DONE, timeOf(item, zone), getString(phraseFor(item.type)));
        if (item.syncDelaySec >= LATE_SYNC_AFTER_SEC) {
            String synced = item.occurredAt.toDate().toInstant().plusSeconds(item.syncDelaySec)
                    .atZone(zone).toLocalTime().format(TIME_FORMAT);
            row.note = getString(R.string.family_note_late_sync, row.time, synced);
        }
        return row;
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
        circle.setImageResource(CareTypeUi.iconFor(row.type));
        @ColorRes int ink;
        switch (row.kind) {
            case DONE:
                ink = R.color.ink;
                circle.setBackgroundResource(R.drawable.bg_timeline_done);
                if (circle.getBackground() instanceof GradientDrawable) {
                    ((GradientDrawable) circle.getBackground().mutate())
                            .setColor(ContextCompat.getColor(this, CareTypeUi.tintFor(row.type)));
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
        if (seenAt == 0L && !notifications.isEmpty()) {
            // 端末に入れた直後は過去のお知らせを未読にしない（いま届いている分までを既読扱い）
            NotificationsActivity.markSeen(this, notifications);
            seenAt = NotificationsActivity.seenAtMillis(this);
        }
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

    /** 今日すでに確認のお知らせを送った枠（routineId）。注記「お知らせ済み」に使う */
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

    private static String timeOf(SummaryRepository.Item item, ZoneId zone) {
        return item.occurredAt.toDate().toInstant().atZone(zone).toLocalTime().format(TIME_FORMAT);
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
            case MEDICINE:
                return R.string.family_phrase_medicine;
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
            case MEDICINE:
                return R.string.family_label_medicine;
            case SLEEP:
            default:
                return R.string.care_sleep;
        }
    }

}
