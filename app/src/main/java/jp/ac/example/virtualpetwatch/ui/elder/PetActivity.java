package jp.ac.example.virtualpetwatch.ui.elder;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.PetState;
import jp.ac.example.virtualpetwatch.domain.PetStateCalculator;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.SyncStatus;
import jp.ac.example.virtualpetwatch.domain.TimeOfDay;
import jp.ac.example.virtualpetwatch.notify.PetPromptScheduler;
import jp.ac.example.virtualpetwatch.notify.PromptStore;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 高齢者向けのペット画面。ペット・今日のお世話件数・4 つの行動ボタン・今日の記録。
 *
 * <ul>
 *   <li>当日の記録は Firestore の購読で表示する。ボタンを押すとローカル書込が即座に
 *       反映され（送信待ち）、サーバーに届くと同期済みに変わる。オフラインを失敗と表示しない</li>
 *   <li>ペットの状態（空腹・通常・就寝）は当日の記録と時刻から決定的に決める。健康の推測ではない</li>
 *   <li>記録済みのボタンには ✓ を付け、色だけに頼らず状態を伝える</li>
 * </ul>
 */
public class PetActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final long THANKS_DURATION_MS = 3_000L;
    private static final long CLOCK_TICK_MS = 60_000L;
    private static final int REQUEST_NOTIFICATIONS = 1;

    private TextView statusText;
    private ImageView petFace;
    private TextView petText;
    private TextView timelineText;
    private View petPanel;
    private final Map<CareType, Button> careButtons = new EnumMap<>(CareType.class);

    private AuthRepository authRepository;
    private CareEventRepository careEventRepository;
    private DeviceRepository deviceRepository;
    private RoutineRepository routineRepository;
    private UsageLogRepository usageLogRepository;
    private PromptStore promptStore;
    private PetPromptScheduler promptScheduler;
    private ListenerRegistration todayListener;
    private ListenerRegistration routineListener;
    /** 購読している「今日」。日付が変わったら購読し直す */
    private LocalDate subscribedDate;

    /** 家族が設定した生活リズムで判定する。未設定なら既定値 */
    private PetStateCalculator petStateCalculator = new PetStateCalculator();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = this::onClockTick;
    private final Runnable clearThanks = this::endThanks;
    /** 「ありがとう」表示中は購読の再描画で上書きしない */
    private boolean showingThanks = false;

    /** 当日に記録済みの種別（購読結果、またはデモモードの端末内記録） */
    private final Set<CareType> recordedToday = EnumSet.noneOf(CareType.class);
    /** デモモード（Firebase 未設定）用の端末内記録。 */
    private final Map<CareType, String> demoTimes = new EnumMap<>(CareType.class);
    private int currentCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pet);

        authRepository = AuthRepository.create(this);
        careEventRepository = CareEventRepository.create(this);
        deviceRepository = DeviceRepository.create(this);
        routineRepository = RoutineRepository.create(this);
        promptStore = new PromptStore(this);
        promptScheduler = new PetPromptScheduler(this);

        TextView accountStatus = findViewById(R.id.account_status);
        statusText = findViewById(R.id.status_text);
        petFace = findViewById(R.id.pet_face);
        petText = findViewById(R.id.pet_text);
        petPanel = findViewById(R.id.pet_panel);
        timelineText = findViewById(R.id.timeline_text);

        Button accountButton = findViewById(R.id.account_button);
        accountButton.setText(authRepository == null ? R.string.action_setup_guide : R.string.action_logout);
        accountButton.setOnClickListener(view -> handleAccountAction());

        Button inviteButton = findViewById(R.id.family_group_button);
        inviteButton.setEnabled(careEventRepository != null);
        inviteButton.setOnClickListener(view -> startActivity(new Intent(this, InviteActivity.class)));
        findViewById(R.id.about_button).setOnClickListener(view ->
                startActivity(new Intent(this, ConsentActivity.class)
                        .putExtra(ConsentActivity.EXTRA_READ_ONLY, true)));

        bindCareButton(R.id.care_wake_button, CareType.WAKE);
        bindCareButton(R.id.care_meal_button, CareType.MEAL);
        bindCareButton(R.id.care_walk_button, CareType.WALK);
        bindCareButton(R.id.care_sleep_button, CareType.SLEEP);

        accountStatus.setText(accountStatusText());
        renderTimeline(List.of());
        renderPet();
        requestNotificationPermissionIfNeeded();
        // 設定の写しから登録しておく（初回起動や設定未取得でも既定時刻でお願いが出る）
        if (careEventRepository != null) {
            promptScheduler.scheduleAll();
        }
    }

    /**
     * Android 13 以上は通知に許可が要る。OS のダイアログの前に、何のための通知かを 1 回だけ説明する
     * （architecture-v2.md §8）。拒否されてもペット画面の表示は同じ文言で続ける。
     */
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || careEventRepository == null) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED || promptStore.notificationAsked()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.notification_rationale_title)
                .setMessage(R.string.notification_rationale_message)
                .setPositiveButton(R.string.notification_rationale_ok, (dialog, which) -> {
                    promptStore.markNotificationAsked();
                    ActivityCompat.requestPermissions(this,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
                })
                .setNegativeButton(R.string.notification_rationale_later, (dialog, which) ->
                        promptStore.markNotificationAsked())
                .show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        subscribeToday();
        subscribeRoutines();
        handler.postDelayed(clockTick, CLOCK_TICK_MS);
        if (usageLogRepository != null && careEventRepository != null) {
            usageLogRepository.appOpened(careEventRepository.getGroupId());
        }
    }

    /** 家族の設定した生活リズムを購読し、ペット状態の判定に使う。 */
    private void subscribeRoutines() {
        if (routineRepository == null || careEventRepository == null || routineListener != null) {
            return;
        }
        routineListener = routineRepository.listen(careEventRepository.getGroupId(),
                new RoutineRepository.Listener() {
                    @Override
                    public void onChanged(Map<CareType, RoutineSchedule> routines) {
                        petStateCalculator = new PetStateCalculator(routines);
                        renderPet();
                        // 家族が設定を変えたら、おねがいの時刻も登録し直す
                        promptStore.saveRoutines(routines);
                        promptScheduler.scheduleAll();
                    }

                    @Override
                    public void onError(Exception error) {
                        // 既定値のまま続行する
                    }
                });
    }

    /** 当日分の購読を開始する。既存の購読があれば外してから張り直す。 */
    private void subscribeToday() {
        if (careEventRepository == null) {
            return;
        }
        if (todayListener != null) {
            todayListener.remove();
        }
        subscribedDate = LocalDate.now();
        todayListener = careEventRepository.listenToday(new CareEventRepository.Listener() {
            @Override
            public void onChanged(List<CareEventRepository.CareEvent> events) {
                renderTimeline(events);
            }

            @Override
            public void onError(Exception error) {
                statusText.setText(R.string.care_count_load_failed);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        heartbeat();
        renderPet();
    }

    @Override
    protected void onStop() {
        if (todayListener != null) {
            todayListener.remove();
            todayListener = null;
        }
        if (routineListener != null) {
            routineListener.remove();
            routineListener = null;
        }
        handler.removeCallbacks(clockTick);
        handler.removeCallbacks(clearThanks);
        showingThanks = false;
        super.onStop();
    }

    private void bindCareButton(int id, CareType type) {
        Button button = findViewById(id);
        careButtons.put(type, button);
        button.setOnClickListener(view -> recordCare(type));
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

    private void recordCare(CareType type) {
        String label = labelFor(type);
        showThanks(label);

        if (careEventRepository == null) {
            // デモモード: 端末内だけで表示する
            demoTimes.put(type, LocalTime.now().format(TIME_FORMAT));
            recordedToday.add(type);
            renderDemoTimeline();
            renderButtons();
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

    private void onClockTick() {
        // 0 時をまたいだら前日の記録で判定し続けないよう、当日分を購読し直す
        if (subscribedDate != null && !LocalDate.now().equals(subscribedDate)) {
            recordedToday.clear();
            subscribeToday();
        }
        renderPet();
        handler.postDelayed(clockTick, CLOCK_TICK_MS);
    }

    // ── ペット表示 ──

    /** お世話直後の「ありがとう」。数秒後に通常の状態表示へ戻す。 */
    private void showThanks(String label) {
        handler.removeCallbacks(clearThanks);
        showingThanks = true;
        petFace.setImageResource(R.drawable.pet_happy);
        petText.setText(getString(R.string.pet_thanks, label));
        handler.postDelayed(clearThanks, THANKS_DURATION_MS);
    }

    private void endThanks() {
        showingThanks = false;
        renderPet();
    }

    /** 記録と時刻からペットの状態と背景（時間帯）を決めて描く。 */
    private void renderPet() {
        if (showingThanks) {
            return;
        }
        LocalTime now = LocalTime.now();
        PetState state = petStateCalculator.calculate(now, recordedToday);
        switch (state) {
            case HUNGRY:
                petFace.setImageResource(R.drawable.pet_hungry);
                petText.setText(R.string.pet_hungry);
                break;
            case SLEEPING:
                petFace.setImageResource(R.drawable.pet_sleeping);
                petText.setText(R.string.pet_sleeping);
                break;
            case NORMAL:
            default:
                petFace.setImageResource(R.drawable.pet_normal);
                petText.setText(R.string.pet_waiting);
                break;
        }
        petPanel.setBackgroundColor(ContextCompat.getColor(this, panelColorFor(TimeOfDay.from(now))));
    }

    private static int panelColorFor(TimeOfDay timeOfDay) {
        switch (timeOfDay) {
            case MORNING:
                return R.color.panel_morning;
            case EVENING:
                return R.color.panel_evening;
            case NIGHT:
                return R.color.panel_night;
            case DAY:
            default:
                return R.color.panel_day;
        }
    }

    // ── 記録の表示 ──

    private void renderTimeline(List<CareEventRepository.CareEvent> events) {
        boolean anyPending = false;
        recordedToday.clear();
        StringBuilder text = new StringBuilder(getString(R.string.timeline_header));
        for (CareEventRepository.CareEvent event : events) {
            recordedToday.add(event.getType());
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
        if (careEventRepository != null) {
            // アラーム受信時に「今日は記録済みか」を判断するための写し
            promptStore.saveRecordedToday(recordedToday);
        }

        currentCount = events.size();
        if (events.isEmpty()) {
            statusText.setText(getString(R.string.care_count_today, 0));
        } else if (anyPending) {
            statusText.setText(getString(R.string.care_count_pending, currentCount));
        } else {
            statusText.setText(getString(R.string.care_count_synced, currentCount));
        }
        renderButtons();
        renderPet();
    }

    /** 記録済みのボタンに ✓ を付ける（色に頼らない状態表示）。 */
    private void renderButtons() {
        for (Map.Entry<CareType, Button> entry : careButtons.entrySet()) {
            CareType type = entry.getKey();
            String label = labelFor(type);
            entry.getValue().setText(recordedToday.contains(type)
                    ? getString(R.string.care_done_format, label)
                    : label);
        }
    }

    private void renderDemoTimeline() {
        StringBuilder text = new StringBuilder(getString(R.string.timeline_header));
        for (Map.Entry<CareType, String> entry : demoTimes.entrySet()) {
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
