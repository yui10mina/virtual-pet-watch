package jp.ac.example.virtualpetwatch.ui.elder;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.SyncStatus;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;

/**
 * 高齢者向けのペット画面。ペット・今日のお世話件数・4 つの行動ボタン・今日の記録。
 *
 * 当日の記録は Firestore の購読で表示する。ボタンを押すとローカル書込が即座に
 * 反映され（送信待ち）、サーバーに届くと同期済みに変わる。オフラインを失敗と表示しない。
 */
public class PetActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private TextView statusText;
    private TextView petText;
    private TextView timelineText;

    private AuthRepository authRepository;
    private CareEventRepository careEventRepository;
    private DeviceRepository deviceRepository;
    private ListenerRegistration todayListener;

    /** デモモード（Firebase 未設定）用の端末内記録。 */
    private final java.util.Map<CareType, String> demoTimes = new java.util.EnumMap<>(CareType.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pet);

        authRepository = AuthRepository.create(this);
        careEventRepository = CareEventRepository.create(this);
        deviceRepository = DeviceRepository.create(this);

        TextView accountStatus = findViewById(R.id.account_status);
        statusText = findViewById(R.id.status_text);
        petText = findViewById(R.id.pet_text);
        timelineText = findViewById(R.id.timeline_text);

        Button accountButton = findViewById(R.id.account_button);
        accountButton.setText(authRepository == null ? R.string.action_setup_guide : R.string.action_logout);
        accountButton.setOnClickListener(view -> handleAccountAction());

        Button inviteButton = findViewById(R.id.family_group_button);
        inviteButton.setEnabled(careEventRepository != null);
        inviteButton.setOnClickListener(view -> startActivity(new Intent(this, InviteActivity.class)));

        bindCareButton(R.id.care_wake_button, CareType.WAKE);
        bindCareButton(R.id.care_meal_button, CareType.MEAL);
        bindCareButton(R.id.care_walk_button, CareType.WALK);
        bindCareButton(R.id.care_sleep_button, CareType.SLEEP);

        accountStatus.setText(accountStatusText());
        statusText.setText(getString(R.string.care_count_today, 0));
        renderTimeline(List.of(), false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (careEventRepository != null) {
            todayListener = careEventRepository.listenToday(new CareEventRepository.Listener() {
                @Override
                public void onChanged(List<CareEventRepository.CareEvent> events, boolean fromCache) {
                    renderTimeline(events, fromCache);
                }

                @Override
                public void onError(Exception error) {
                    statusText.setText(R.string.care_count_load_failed);
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        heartbeat();
    }

    @Override
    protected void onStop() {
        if (todayListener != null) {
            todayListener.remove();
            todayListener = null;
        }
        super.onStop();
    }

    private void bindCareButton(int id, CareType type) {
        Button button = findViewById(id);
        button.setOnClickListener(view -> recordCare(type, button.getText().toString()));
    }

    private String accountStatusText() {
        if (authRepository == null) {
            return getString(R.string.status_demo_mode);
        }
        FirebaseUser user = authRepository.getCurrentUser();
        if (user == null) {
            return getString(R.string.status_not_logged_in);
        }
        return getString(R.string.status_logged_in, user.getEmail());
    }

    private void handleAccountAction() {
        if (authRepository != null) {
            authRepository.signOut();
        }
        AppRouter.routeAndFinish(this);
    }

    private void recordCare(CareType type, String label) {
        petText.setText(getString(R.string.pet_thanks, label));

        if (careEventRepository == null) {
            // デモモード: 端末内だけで表示する
            demoTimes.put(type, java.time.LocalTime.now().format(TIME_FORMAT));
            renderDemoTimeline();
            return;
        }

        // 表示の更新は購読側（listenToday）が行う。ここでは本当の失敗だけを扱う。
        careEventRepository.saveCareEvent(type, label).addOnFailureListener(this, error ->
                statusText.setText(getString(R.string.care_count_sync_failed, currentCount)));
        heartbeat();
    }

    private void heartbeat() {
        if (deviceRepository == null || careEventRepository == null) {
            return;
        }
        deviceRepository.touch(careEventRepository.getGroupId(), FirestoreFields.ROLE_ELDER);
    }

    private int currentCount = 0;

    private void renderTimeline(List<CareEventRepository.CareEvent> events, boolean fromCache) {
        boolean anyPending = false;
        StringBuilder text = new StringBuilder("\n").append(getString(R.string.timeline_header));
        for (CareEventRepository.CareEvent event : events) {
            SyncStatus status = SyncStatus.forElder(event.isPendingWrite());
            anyPending |= status == SyncStatus.PENDING;
            text.append("\n")
                    .append(formatEventTime(event.getOccurredAt()))
                    .append("  ")
                    .append(event.getLabel())
                    .append("  ")
                    .append(getString(status == SyncStatus.PENDING ? R.string.sync_pending : R.string.sync_done));
        }
        timelineText.setText(text.toString());

        currentCount = events.size();
        if (events.isEmpty()) {
            statusText.setText(getString(R.string.care_count_today, 0));
        } else if (anyPending) {
            statusText.setText(getString(R.string.care_count_pending, currentCount));
        } else {
            statusText.setText(getString(R.string.care_count_synced, currentCount));
        }
    }

    private void renderDemoTimeline() {
        StringBuilder text = new StringBuilder("\n").append(getString(R.string.timeline_header));
        for (java.util.Map.Entry<CareType, String> entry : demoTimes.entrySet()) {
            text.append("\n").append(entry.getValue()).append("  ")
                    .append(labelFor(entry.getKey())).append("  ")
                    .append(getString(R.string.sync_local));
        }
        timelineText.setText(text.toString());
        statusText.setText(getString(R.string.care_count_today, demoTimes.size()));
    }

    private String labelFor(CareType type) {
        switch (type) {
            case WAKE:
                return getString(R.string.care_wake);
            case MEAL:
                return getString(R.string.care_meal);
            case WALK:
                return getString(R.string.care_walk);
            case SLEEP:
            default:
                return getString(R.string.care_sleep);
        }
    }

    private String formatEventTime(Timestamp occurredAt) {
        if (occurredAt == null) {
            return getString(R.string.time_unknown);
        }
        return occurredAt.toDate().toInstant()
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .format(TIME_FORMAT);
    }
}
