package jp.ac.example.virtualpetwatch.ui.family;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.ListenerRegistration;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.NotificationRepository;

/** 家族向けの確認通知の履歴（新しい順に 20 件）。 */
public class NotificationsActivity extends AppCompatActivity {

    private static final String PREFS = "family";
    private static final String KEY_SEEN_AT = "notifications_seen_at";

    /** お知らせ画面を最後に開いたときの、いちばん新しいお知らせの時刻（ミリ秒）。未読バッジに使う */
    static long seenAtMillis(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_SEEN_AT, 0L);
    }

    private static final DateTimeFormatter WHEN_FORMAT =
            DateTimeFormatter.ofPattern("M/d H:mm", Locale.JAPANESE);

    private LinearLayout container;
    private TextView emptyText;
    private GroupRepository groupRepository;
    private NotificationRepository notificationRepository;
    private ListenerRegistration listener;
    private String groupId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);
        groupRepository = GroupRepository.create(this);
        notificationRepository = NotificationRepository.create(this);
        container = findViewById(R.id.notification_container);
        emptyText = findViewById(R.id.empty_text);
        findViewById(R.id.back_button).setOnClickListener(view -> finish());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (groupRepository == null || notificationRepository == null) {
            emptyText.setText(R.string.family_load_failed);
            return;
        }
        if (groupId != null) {
            subscribe();
            return;
        }
        groupRepository.loadMembership()
                .addOnSuccessListener(this, membership -> {
                    if (membership == null || membership.getGroupId() == null) {
                        emptyText.setText(R.string.family_no_group);
                        return;
                    }
                    groupId = membership.getGroupId();
                    subscribe();
                })
                .addOnFailureListener(this, error -> emptyText.setText(R.string.family_load_failed));
    }

    @Override
    protected void onStop() {
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        super.onStop();
    }

    private void subscribe() {
        if (listener != null) {
            return;
        }
        listener = notificationRepository.listenRecent(groupId, new NotificationRepository.Listener() {
            @Override
            public void onChanged(List<NotificationRepository.Item> items) {
                render(items);
            }

            @Override
            public void onError(Exception error) {
                container.removeAllViews();
                emptyText.setText(R.string.family_load_failed);
                emptyText.setVisibility(View.VISIBLE);
            }
        });
    }

    private void render(List<NotificationRepository.Item> items) {
        markSeen(this, items);
        container.removeAllViews();
        if (items.isEmpty()) {
            emptyText.setText(R.string.notifications_empty);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }
        emptyText.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (NotificationRepository.Item item : items) {
            View row = inflater.inflate(R.layout.item_notification_row, container, false);
            TextView when = row.findViewById(R.id.row_when);
            TextView message = row.findViewById(R.id.row_message);
            TextView state = row.findViewById(R.id.row_state);
            when.setText(item.createdAt == null ? item.localDate
                    : item.createdAt.toDate().toInstant().atZone(ZoneId.systemDefault()).format(WHEN_FORMAT));
            message.setText(item.message);
            state.setText(stateLabel(item.state));
            container.addView(row);
        }
    }

    /** いま届いているお知らせまでを既読にする（画面を開いている間に届いたものも含む） */
    static void markSeen(Context context, List<NotificationRepository.Item> items) {
        long latest = seenAtMillis(context);
        for (NotificationRepository.Item item : items) {
            if (item.createdAt != null) {
                latest = Math.max(latest, item.createdAt.toDate().getTime());
            }
        }
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putLong(KEY_SEEN_AT, latest).apply();
    }

    private String stateLabel(String state) {
        if ("resolved".equals(state)) {
            return getString(R.string.notification_state_resolved);
        }
        if ("failed".equals(state)) {
            return getString(R.string.notification_state_failed);
        }
        if ("pending".equals(state)) {
            return getString(R.string.notification_state_pending);
        }
        return getString(R.string.notification_state_sent);
    }
}
