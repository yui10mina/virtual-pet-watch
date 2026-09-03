package jp.ac.example.virtualpetwatch.ui.elder;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;

/**
 * 高齢者向けのペット画面。ペット・今日のお世話件数・4 つの行動ボタン・今日の記録。
 * 家族はここに来ない（AppRouter が FamilyHomeActivity へ振り分ける）。
 */
public class PetActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private TextView statusText;
    private TextView petText;
    private TextView timelineText;

    private AuthRepository authRepository;
    private CareEventRepository careEventRepository;

    private final Map<CareType, TimelineEntry> timeline = new EnumMap<>(CareType.class);
    private final List<CareType> timelineOrder = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pet);

        authRepository = AuthRepository.create(this);
        careEventRepository = CareEventRepository.create(this);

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
        renderTimeline();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadTodayCareEvents();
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
        TimelineEntry entry = timeline.get(type);
        if (entry == null) {
            entry = new TimelineEntry(label);
            timeline.put(type, entry);
            timelineOrder.add(type);
        }
        entry.time = LocalTime.now().format(TIME_FORMAT);
        entry.syncStatusRes = careEventRepository == null ? R.string.sync_local : R.string.sync_pending;

        petText.setText(getString(R.string.pet_thanks, label));
        statusText.setText(getString(R.string.care_count_today, timeline.size()));
        renderTimeline();

        if (careEventRepository == null) {
            return;
        }

        TimelineEntry currentEntry = entry;
        careEventRepository.saveCareEvent(type, label).addOnCompleteListener(this, task -> {
            if (task.isSuccessful()) {
                currentEntry.syncStatusRes = R.string.sync_done;
                statusText.setText(getString(R.string.care_count_synced, timeline.size()));
            } else {
                currentEntry.syncStatusRes = R.string.sync_failed;
                statusText.setText(getString(R.string.care_count_sync_failed, timeline.size()));
            }
            renderTimeline();
        });
    }

    private void loadTodayCareEvents() {
        if (careEventRepository == null) {
            return;
        }
        careEventRepository.loadTodayCareEvents()
                .addOnSuccessListener(this, this::restoreTodayCareEvents)
                .addOnFailureListener(this, exception ->
                        statusText.setText(R.string.care_count_load_failed));
    }

    private void restoreTodayCareEvents(List<CareEventRepository.CareEvent> events) {
        timeline.clear();
        timelineOrder.clear();
        for (CareEventRepository.CareEvent event : events) {
            TimelineEntry entry = new TimelineEntry(event.getLabel());
            entry.time = formatEventTime(event.getOccurredAt());
            entry.syncStatusRes = R.string.sync_done;
            if (timeline.put(event.getType(), entry) == null) {
                timelineOrder.add(event.getType());
            }
        }
        renderTimeline();
        statusText.setText(getString(R.string.care_count_synced, timeline.size()));
    }

    private void renderTimeline() {
        StringBuilder text = new StringBuilder("\n").append(getString(R.string.timeline_header));
        for (CareType type : timelineOrder) {
            TimelineEntry entry = timeline.get(type);
            if (entry == null) {
                continue;
            }
            text.append("\n")
                    .append(entry.time)
                    .append("  ")
                    .append(entry.label)
                    .append("  ")
                    .append(getString(entry.syncStatusRes));
        }
        timelineText.setText(text.toString());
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

    private static final class TimelineEntry {
        private final String label;
        private String time = "--:--";
        private int syncStatusRes = R.string.sync_pending;

        private TimelineEntry(String label) {
            this.label = label;
        }
    }
}
