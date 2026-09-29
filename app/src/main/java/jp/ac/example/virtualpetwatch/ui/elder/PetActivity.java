package jp.ac.example.virtualpetwatch.ui.elder;

import android.Manifest;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ListenerRegistration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.PetState;
import jp.ac.example.virtualpetwatch.domain.PetStateCalculator;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.TimeOfDay;
import jp.ac.example.virtualpetwatch.notify.PetPromptScheduler;
import jp.ac.example.virtualpetwatch.notify.PromptStore;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 本人のペット画面（案A「あたたかい部屋」）。
 *
 * <ul>
 *   <li>ペットを部屋のシーンに置き、吹き出し・器・ボール・毛布が当日の記録と時刻に反応する。
 *       ペットの状態は {@link PetStateCalculator} が記録と時刻から決定的に決める（健康の推測ではない）</li>
 *   <li>4 つのボタンはペットへの声かけ（おはよう／ごはん／おさんぽ／おやすみ）。1 タップで記録し、
 *       記録済みは白地になって右上に時刻だけを添える</li>
 *   <li>記録の一覧は「ポチの日記」。ペット目線の一文で、同期状態・件数・家族への言及は出さない
 *       （監視されている感覚を戻さないため。同期はサーバーと家族画面が扱う）</li>
 *   <li>「家族を招待」「ログアウト」は日常では使わないので「説明」画面の下に置く</li>
 * </ul>
 */
public class PetActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
    private static final long THANKS_DURATION_MS = 3_000L;
    private static final long CLOCK_TICK_MS = 60_000L;
    private static final int REQUEST_NOTIFICATIONS = 1;
    private static final CareType[] DIARY_ORDER = {CareType.WAKE, CareType.MEAL, CareType.WALK, CareType.SLEEP};
    /** デバッグビルドだけ: 時刻を固定して部屋の見え方を確かめる（DebugSceneReceiver から渡す） */
    public static final String EXTRA_DEBUG_TIME = "debug_time";
    private LocalTime debugTime;

    private TextView dateText;
    private View petPanel;
    private View roomFloor;
    private View roomRug;
    private ImageView roomWindow;
    private ImageView roomBowl;
    private ImageView roomBall;
    private ImageView petFace;
    private ImageView petBlanket;
    private TextView petText;
    private TextView diaryTitle;
    private TextView diaryEmpty;
    private LinearLayout diaryRows;
    private final Map<CareType, MaterialButton> careButtons = new EnumMap<>(CareType.class);
    private final Map<CareType, TextView> careTimes = new EnumMap<>(CareType.class);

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
    /** 当日の記録の時刻（表示用）。デモモードでは端末内の値 */
    private final Map<CareType, String> recordedTimes = new EnumMap<>(CareType.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pet);

        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            debugTime = RoutineSchedule.parseTime(getIntent().getStringExtra(EXTRA_DEBUG_TIME));
        }
        careEventRepository = CareEventRepository.create(this);
        deviceRepository = DeviceRepository.create(this);
        routineRepository = RoutineRepository.create(this);
        usageLogRepository = UsageLogRepository.create(this);
        promptStore = new PromptStore(this);
        promptScheduler = new PetPromptScheduler(this);

        dateText = findViewById(R.id.date_text);
        petPanel = findViewById(R.id.pet_panel);
        roomFloor = findViewById(R.id.room_floor);
        roomRug = findViewById(R.id.room_rug);
        roomWindow = findViewById(R.id.room_window);
        roomBowl = findViewById(R.id.room_bowl);
        roomBall = findViewById(R.id.room_ball);
        petFace = findViewById(R.id.pet_face);
        petBlanket = findViewById(R.id.pet_blanket);
        petText = findViewById(R.id.pet_text);
        diaryTitle = findViewById(R.id.diary_title);
        diaryEmpty = findViewById(R.id.diary_empty);
        diaryRows = findViewById(R.id.diary_rows);

        String petName = getString(R.string.pet_name);
        diaryTitle.setText(getString(R.string.diary_title, petName));
        ((TextView) findViewById(R.id.diary_caption)).setText(getString(R.string.diary_caption, petName));
        diaryEmpty.setText(getString(R.string.diary_empty, petName));
        dateText.setText(LocalDate.now().format(DATE_FORMAT));

        findViewById(R.id.about_button).setOnClickListener(view ->
                startActivity(new Intent(this, ConsentActivity.class)
                        .putExtra(ConsentActivity.EXTRA_READ_ONLY, true)
                        .putExtra(ConsentActivity.EXTRA_ELDER_TOOLS, true)));

        bindCareButton(R.id.care_wake, CareType.WAKE, R.drawable.ic_sun);
        bindCareButton(R.id.care_meal, CareType.MEAL, R.drawable.ic_bowl);
        bindCareButton(R.id.care_walk, CareType.WALK, R.drawable.ic_paw);
        bindCareButton(R.id.care_sleep, CareType.SLEEP, R.drawable.ic_moon);

        renderDiary();
        renderButtons();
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
                applyEvents(events);
            }

            @Override
            public void onError(Exception error) {
                // 読み込めないときもエラー表示にせず、ペットの言葉で（再購読は次回の onStart で）
                showRetryWords();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        dateText.setText(LocalDate.now().format(DATE_FORMAT));
        heartbeat();
        renderPet();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // デバッグの固定時刻を差し替えて描き直す（既に開いている画面に届いたとき）
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            debugTime = RoutineSchedule.parseTime(intent.getStringExtra(EXTRA_DEBUG_TIME));
            renderPet();
        }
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

    private void bindCareButton(int includeId, CareType type, @DrawableRes int icon) {
        View cell = findViewById(includeId);
        MaterialButton button = cell.findViewById(R.id.care_button);
        TextView time = cell.findViewById(R.id.care_time);
        button.setText(labelFor(type));
        button.setIconResource(icon);
        button.setOnClickListener(view -> recordCare(type));
        careButtons.put(type, button);
        careTimes.put(type, time);
    }

    private void recordCare(CareType type) {
        showThanks(type);

        if (careEventRepository == null) {
            // デモモード: 端末内だけで表示する
            recordedToday.add(type);
            recordedTimes.put(type, LocalTime.now().format(TIME_FORMAT));
            renderDiary();
            renderButtons();
            return;
        }

        // 表示の更新は購読側（listenToday）が行う。ここでは本当の失敗だけを知らせる
        careEventRepository.saveCareEvent(type, labelFor(type)).addOnFailureListener(this, error -> showRetryWords());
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
            recordedTimes.clear();
            dateText.setText(LocalDate.now().format(DATE_FORMAT));
            subscribeToday();
        }
        renderPet();
        handler.postDelayed(clockTick, CLOCK_TICK_MS);
    }

    // ── ペットと部屋 ──

    /** お世話直後の「ありがとう」。行動ごとの言葉で、数秒後に通常の状態表示へ戻す。 */
    private void showThanks(CareType type) {
        handler.removeCallbacks(clearThanks);
        showingThanks = true;
        if (type == CareType.SLEEP) {
            // おやすみは「うれしい」ではなく、眠り表情のまま毛布をかける
            petFace.setImageResource(R.drawable.pet_sleeping);
            petBlanket.setVisibility(View.VISIBLE);
        } else {
            petFace.setImageResource(type == CareType.WALK ? R.drawable.pet_walk : R.drawable.pet_happy);
            petBlanket.setVisibility(View.INVISIBLE);
        }
        petText.setText(thanksFor(type));
        handler.postDelayed(clearThanks, THANKS_DURATION_MS);
    }

    /** 保存できなかったときもエラー表示ではなく、ペットの言葉で伝える（再送はアプリが黙って行う）。 */
    private void showRetryWords() {
        handler.removeCallbacks(clearThanks);
        showingThanks = true;
        petFace.setImageResource(R.drawable.pet_normal);
        petBlanket.setVisibility(View.INVISIBLE);
        petText.setText(R.string.pet_retry);
        handler.postDelayed(clearThanks, THANKS_DURATION_MS);
    }

    private void endThanks() {
        showingThanks = false;
        renderPet();
    }

    /** 表示に使う現在時刻。デバッグの固定時刻があればそれ */
    private LocalTime now() {
        return debugTime != null ? debugTime : LocalTime.now();
    }

    /** 記録と時刻からペットの状態と部屋（時間帯・小物）を決めて描く。 */
    private void renderPet() {
        LocalTime now = now();
        renderRoom(TimeOfDay.from(now));
        roomBowl.setImageResource(recordedToday.contains(CareType.MEAL) ? R.drawable.bowl_full : R.drawable.bowl_empty);
        roomBall.setVisibility(recordedToday.contains(CareType.WALK) ? View.VISIBLE : View.INVISIBLE);
        if (showingThanks) {
            return;
        }
        PetState state = petStateCalculator.calculate(now, recordedToday);
        switch (state) {
            case HUNGRY:
                petFace.setImageResource(R.drawable.pet_hungry);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(R.string.pet_hungry);
                break;
            case SLEEPING:
                petFace.setImageResource(R.drawable.pet_sleeping);
                petBlanket.setVisibility(View.VISIBLE);
                petText.setText(R.string.pet_sleeping);
                break;
            case WAKING:
                petFace.setImageResource(R.drawable.pet_wake);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(R.string.pet_wake);
                break;
            case NORMAL:
            default:
                petFace.setImageResource(R.drawable.pet_normal);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(R.string.pet_waiting);
                break;
        }
    }

    /** 壁・床・敷物・窓を時間帯に合わせる。 */
    private void renderRoom(TimeOfDay timeOfDay) {
        @ColorRes int wall;
        @ColorRes int floor;
        @ColorRes int rug;
        @DrawableRes int window;
        switch (timeOfDay) {
            case MORNING:
                wall = R.color.panel_morning; floor = R.color.floor_morning; rug = R.color.rug_morning;
                window = R.drawable.window_morning;
                break;
            case EVENING:
                wall = R.color.panel_evening; floor = R.color.floor_evening; rug = R.color.rug_evening;
                window = R.drawable.window_evening;
                break;
            case NIGHT:
                wall = R.color.panel_night; floor = R.color.floor_night; rug = R.color.rug_night;
                window = R.drawable.window_night;
                break;
            case DAY:
            default:
                wall = R.color.panel_day; floor = R.color.floor_day; rug = R.color.rug_day;
                window = R.drawable.window_day;
                break;
        }
        tint(petPanel, wall);
        tint(roomFloor, floor);
        tint(roomRug, rug);
        roomWindow.setImageResource(window);
    }

    /** shape drawable の色だけを差し替える（角丸などの形は XML のまま）。 */
    private void tint(View view, @ColorRes int color) {
        if (view.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) view.getBackground().mutate()).setColor(ContextCompat.getColor(this, color));
        }
    }

    // ── 記録の表示 ──

    /** 購読結果を取り込み、日記・ボタン・ペットを描き直す。同期状態は本人には見せない。 */
    private void applyEvents(List<CareEventRepository.CareEvent> events) {
        recordedToday.clear();
        recordedTimes.clear();
        for (CareEventRepository.CareEvent event : events) {
            recordedToday.add(event.getType());
            recordedTimes.put(event.getType(), formatEventTime(event.getOccurredAt()));
        }
        // アラーム受信時に「今日は記録済みか」を判断するための写し
        promptStore.saveRecordedToday(recordedToday);
        renderDiary();
        renderButtons();
        renderPet();
    }

    /** 記録済みのボタンは白地・紺の縁にし、右上に時刻を添える（色だけに頼らない）。 */
    private void renderButtons() {
        int ink = ContextCompat.getColor(this, R.color.ink);
        int white = ContextCompat.getColor(this, R.color.white);
        for (CareType type : CareType.values()) {
            MaterialButton button = careButtons.get(type);
            TextView time = careTimes.get(type);
            if (button == null || time == null) {
                continue;
            }
            boolean done = recordedToday.contains(type);
            button.setBackgroundTintList(ColorStateList.valueOf(done ? white : ink));
            button.setTextColor(done ? ink : white);
            button.setIconTint(ColorStateList.valueOf(done ? ink : white));
            String label = labelFor(type);
            String at = recordedTimes.get(type);
            button.setContentDescription(done && at != null
                    ? getString(R.string.care_button_done_description, label, at)
                    : label);
            time.setText(at == null ? "" : at);
            time.setVisibility(done && at != null ? View.VISIBLE : View.GONE);
        }
    }

    /** 「ポチの日記」。記録を時刻順に、ペット目線の一文で並べる。 */
    private void renderDiary() {
        diaryRows.removeAllViews();
        List<CareType> types = new ArrayList<>();
        for (CareType type : DIARY_ORDER) {
            if (recordedToday.contains(type)) {
                types.add(type);
            }
        }
        types.sort((a, b) -> compareTimes(recordedTimes.get(a), recordedTimes.get(b)));
        diaryEmpty.setVisibility(types.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (CareType type : types) {
            View row = inflater.inflate(R.layout.item_diary_row, diaryRows, false);
            TextView time = row.findViewById(R.id.row_time);
            ImageView icon = row.findViewById(R.id.row_icon);
            TextView text = row.findViewById(R.id.row_text);
            String at = recordedTimes.get(type);
            time.setText(at == null ? getString(R.string.time_unknown) : at);
            icon.setImageResource(iconFor(type));
            icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.ink)));
            tint(icon, tintFor(type));
            text.setText(diaryFor(type));
            diaryRows.addView(row);
        }
    }

    /** "H:mm" 同士を分で比べる。取れない時刻は末尾にする */
    private static int compareTimes(String a, String b) {
        return Integer.compare(minutesOf(a), minutesOf(b));
    }

    private static int minutesOf(String hhmm) {
        if (hhmm == null) {
            return Integer.MAX_VALUE;
        }
        String[] parts = hhmm.split(":");
        if (parts.length != 2) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    // ── 種別ごとの文言・絵 ──

    /** ボタンの文言はペットへの声かけ。CareType の id（wake など）は変えない */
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

    private @StringRes int thanksFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.thanks_wake;
            case MEAL:
                return R.string.thanks_meal;
            case WALK:
                return R.string.thanks_walk;
            case SLEEP:
            default:
                return R.string.thanks_sleep;
        }
    }

    private @StringRes int diaryFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.string.diary_wake;
            case MEAL:
                return R.string.diary_meal;
            case WALK:
                return R.string.diary_walk;
            case SLEEP:
            default:
                return R.string.diary_sleep;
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

    private String formatEventTime(Timestamp occurredAt) {
        if (occurredAt == null) {
            return null;
        }
        return occurredAt.toDate().toInstant()
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .format(TIME_FORMAT);
    }
}
