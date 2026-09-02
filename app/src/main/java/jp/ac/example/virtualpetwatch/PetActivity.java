package jp.ac.example.virtualpetwatch;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PetActivity extends Activity {

    private int careCount = 0;
    private TextView statusText;
    private TextView petText;
    private TextView timelineText;
    private LinearLayout careButtonRow;
    private FirebaseAuthRepository authRepository;
    private CareEventRepository careEventRepository;
    private final Set<String> recordedCareTypes = new HashSet<>();
    private final List<TimelineEntry> timelineEntries = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authRepository = FirebaseAuthRepository.create(this);
        careEventRepository = CareEventRepository.create(this);
        setContentView(createContentView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statusText != null) {
            loadAccountMode();
        }
    }

    private LinearLayout createContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(20), dp(24), dp(20));
        root.setBackgroundColor(Color.rgb(245, 248, 250));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("仮想ペット見守り");
        title.setTextSize(26f);
        title.setTextColor(Color.rgb(24, 55, 91));
        title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(52), 1f));

        Button accountButton = new Button(this);
        accountButton.setText(authRepository == null ? "設定案内" : "ログアウト");
        accountButton.setOnClickListener(view -> handleAccountAction());
        header.addView(accountButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(52)
        ));
        root.addView(header, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText(accountStatusText());
        subtitle.setTextSize(14f);
        subtitle.setTextColor(Color.DKGRAY);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 0, 0, dp(12));
        root.addView(subtitle, matchWrap());

        Button groupButton = new Button(this);
        groupButton.setText("家族を招待／招待コードで参加");
        groupButton.setOnClickListener(view -> startActivity(
                new Intent(this, FamilyInviteActivity.class)));
        root.addView(groupButton, matchWrap());

        petText = new TextView(this);
        petText.setText("🐶\n\n元気に待ってるよ");
        petText.setTextSize(30f);
        petText.setGravity(Gravity.CENTER);
        petText.setTextColor(Color.rgb(24, 55, 91));
        petText.setBackgroundColor(Color.rgb(224, 239, 239));
        root.addView(petText, new LinearLayout.LayoutParams(-1, dp(230)));

        statusText = new TextView(this);
        statusText.setText("今日のお世話: 0件");
        statusText.setTextSize(18f);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(16), 0, dp(12));
        root.addView(statusText, matchWrap());

        careButtonRow = new LinearLayout(this);
        careButtonRow.setOrientation(LinearLayout.HORIZONTAL);
        careButtonRow.setGravity(Gravity.CENTER);
        String[] labels = {"起床", "ごはん", "おさんぽ", "おやすみ"};
        for (String label : labels) {
            Button button = new Button(this);
            button.setText(label);
            button.setTextSize(13f);
            button.setOnClickListener(view -> recordCare(label));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(58), 1f);
            params.setMargins(dp(3), 0, dp(3), 0);
            careButtonRow.addView(button, params);
        }
        root.addView(careButtonRow, matchWrap());

        timelineText = new TextView(this);
        timelineText.setText("\n今日の記録");
        timelineText.setTextSize(15f);
        timelineText.setTextColor(Color.DKGRAY);
        timelineText.setPadding(dp(8), dp(12), dp(8), 0);
        root.addView(timelineText, new LinearLayout.LayoutParams(-1, 0, 1f));

        return root;
    }

    private String accountStatusText() {
        if (authRepository == null) {
            return "Firebase未設定（デモモード）";
        }
        FirebaseUser user = authRepository.getCurrentUser();
        if (user == null) {
            return "ログインしていません";
        }
        return "ログイン中: " + user.getEmail();
    }

    private void handleAccountAction() {
        if (authRepository == null) {
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        authRepository.signOut();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private void recordCare(String label) {
        if (recordedCareTypes.add(label)) {
            careCount += 1;
        }
        statusText.setText("今日のお世話: " + careCount + "件");
        petText.setText("🐶\n\n「" + label + "」ありがとう！");

        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        TimelineEntry entry = findTimelineEntry(label);
        if (entry == null) {
            entry = new TimelineEntry(label);
            timelineEntries.add(entry);
        }
        entry.time = time;
        entry.syncStatus = careEventRepository == null ? "○" : "同期中";
        renderTimeline();

        if (careEventRepository == null) {
            return;
        }

        TimelineEntry currentEntry = entry;
        careEventRepository.saveCareEvent(label).addOnCompleteListener(this, task -> {
            if (task.isSuccessful()) {
                currentEntry.syncStatus = "同期済み";
                renderTimeline();
                statusText.setText("今日のお世話: " + careCount + "件（同期済み）");
            } else {
                currentEntry.syncStatus = "同期失敗";
                renderTimeline();
                statusText.setText("今日のお世話: " + careCount + "件（同期失敗）");
            }
        });
    }

    private void loadTodayCareEvents() {
        if (careEventRepository == null) {
            return;
        }

        careEventRepository.loadTodayCareEvents()
                .addOnSuccessListener(this, this::restoreTodayCareEvents)
                .addOnFailureListener(this, exception ->
                        statusText.setText("今日のお世話: 取得失敗"));
    }

    private void loadAccountMode() {
        FamilyInviteRepository repository = FamilyInviteRepository.create(this);
        if (repository == null) {
            loadTodayCareEvents();
            return;
        }

        repository.loadMembership().addOnCompleteListener(this, task -> {
            if (!task.isSuccessful() || task.getResult() == null
                    || !"family".equals(task.getResult().getRole())) {
                loadTodayCareEvents();
                return;
            }

            careButtonRow.setVisibility(View.GONE);
            petText.setText("🐶\n\n家族グループに参加中");
            statusText.setText("家族タイムラインは次の実装で追加します");
            timelineText.setText("\n家族向けタイムラインは次の実装で追加します");
        });
    }

    private void restoreTodayCareEvents(List<CareEventRepository.CareEvent> events) {
        careCount = 0;
        recordedCareTypes.clear();
        timelineEntries.clear();

        for (CareEventRepository.CareEvent event : events) {
            if (recordedCareTypes.add(event.getLabel())) {
                careCount += 1;
            }
            TimelineEntry entry = new TimelineEntry(event.getLabel());
            entry.time = formatEventTime(event.getOccurredAt());
            entry.syncStatus = "同期済み";
            timelineEntries.add(entry);
        }
        renderTimeline();
        statusText.setText("今日のお世話: " + careCount + "件（同期済み）");
    }

    private TimelineEntry findTimelineEntry(String label) {
        for (TimelineEntry entry : timelineEntries) {
            if (entry.label.equals(label)) {
                return entry;
            }
        }
        return null;
    }

    private void renderTimeline() {
        StringBuilder text = new StringBuilder("\n今日の記録");
        for (TimelineEntry entry : timelineEntries) {
            text.append("\n")
                    .append(entry.time)
                    .append("  ")
                    .append(entry.label)
                    .append("  ")
                    .append(entry.syncStatus);
        }
        timelineText.setText(text.toString());
    }

    private String formatEventTime(Timestamp occurredAt) {
        if (occurredAt == null) {
            return "--:--";
        }
        return occurredAt.toDate().toInstant()
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalTime()
                .format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private static final class TimelineEntry {
        private final String label;
        private String time = "--:--";
        private String syncStatus = "同期中";

        private TimelineEntry(String label) {
            this.label = label;
        }
    }
}
