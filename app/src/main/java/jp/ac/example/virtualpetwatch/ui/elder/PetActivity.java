package jp.ac.example.virtualpetwatch.ui.elder;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.CareEventRepository;
import jp.ac.example.virtualpetwatch.data.DeviceRepository;
import jp.ac.example.virtualpetwatch.data.FirestoreFields;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.PetRepository;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.data.UsageLogRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.DiaryOrder;
import jp.ac.example.virtualpetwatch.domain.PetGrowth;
import jp.ac.example.virtualpetwatch.domain.PetSpecies;
import jp.ac.example.virtualpetwatch.domain.PetState;
import jp.ac.example.virtualpetwatch.domain.PetStateCalculator;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.domain.SlotKey;
import jp.ac.example.virtualpetwatch.domain.RoomItems;
import jp.ac.example.virtualpetwatch.domain.TimeOfDay;
import jp.ac.example.virtualpetwatch.domain.WakeSleepButton;
import jp.ac.example.virtualpetwatch.notify.PetPromptScheduler;
import jp.ac.example.virtualpetwatch.notify.PromptStore;
import jp.ac.example.virtualpetwatch.ui.common.CareTypeUi;
import jp.ac.example.virtualpetwatch.ui.common.ConsentActivity;

/**
 * 本人のペット画面（案A「あたたかい部屋」）。
 *
 * <ul>
 *   <li>ペットを部屋のシーンに置き、吹き出し・器・ボール・毛布が当日の記録と時刻に反応する。
 *       ペットの状態は {@link PetStateCalculator} が記録と時刻から決定的に決める（健康の推測ではない）</li>
 *   <li>ボタンは 4 枠。左上は「おはよう」と「おやすみ」を交互に出す 1 つのボタン（昼寝も記録できる。
 *       {@link WakeSleepButton}）、ほかは ごはん／おさんぽ／おくすり。1 タップで記録し、
 *       記録済みは白地になって右上に時刻だけを添える</li>
 *   <li>ごはんなどは家族が時刻の枠を複数置ける。押したときにどの枠の記録になるかは
 *       {@link Routines#targetSlot}（直近の過ぎた枠が未記録ならそこ、でなければ一番近い枠）</li>
 *   <li>押し間違いは、いま書いた日記の行に 10 秒間だけ出る「とりけす」で戻せる</li>
 *   <li>ペットは本人が選んだ 1 匹（{@link ChoosePetActivity}）。お世話を重ねると育って姿と名前が変わる。
 *       はじめは卵で、最初のお世話で生まれる。点数は見せず、一度育ったら戻さない（{@link PetGrowth}）</li>
 *   <li>記録の一覧は「◯◯の日記」。ペット目線の一文で、同期状態・件数・家族への言及は出さない
 *       （監視されている感覚を戻さないため。同期はサーバーと家族画面が扱う）</li>
 *   <li>「家族を招待」「ログアウト」は日常では使わないので「説明」画面の下に置く</li>
 * </ul>
 */
public class PetActivity extends AppCompatActivity {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
    private static final long THANKS_DURATION_MS = 3_000L;
    /** 「とりけす」を出しておく時間 */
    private static final long UNDO_WINDOW_MS = 10_000L;
    private static final long CLOCK_TICK_MS = 60_000L;
    private static final int REQUEST_NOTIFICATIONS = 1;
    private static final String STATE_ASKED_TO_CHOOSE = "asked_to_choose";
    /** デバッグビルドだけ: 時刻を固定して部屋の見え方を確かめる（DebugSceneReceiver から渡す） */
    public static final String EXTRA_DEBUG_TIME = "debug_time";
    private LocalTime debugTime;
    /** デバッグビルドだけ: 成長の点数を差し替えて、育つところを確かめる（DebugPetReceiver から渡す） */
    public static final String EXTRA_DEBUG_POINTS = "debug_points";
    /** 卵が揺れてから生まれるまで */
    private static final long HATCH_SHAKE_MS = 700L;
    /** 育ったことを伝える言葉を出しておく時間（ふだんの「ありがとう」より長く見せる） */
    private static final long GREW_DURATION_MS = 8_000L;

    private TextView dateText;
    /**
     * 部屋の高さを決めるのに使う、ふだん出る中でいちばん長い吹き出しの言葉。
     * 進化や小物のお祝い（数秒だけ出る）は入れない。入れると、幅の狭い端末で部屋がいつも高くなる。
     */
    private static final int[] BUBBLE_LONGEST = {
            R.string.pet_hungry, R.string.pet_egg, R.string.pet_soon,
            R.string.thanks_walk, R.string.thanks_medicine,
    };
    /** 吹き出しの下端がここ（部屋の上からの dp）までなら、部屋の高さは変えない。窓と棚の小物の上端の少し上。 */
    private static final int BUBBLE_ROOM_DP = 88;

    private View petPanel;
    private View roomFloor;
    private View roomRug;
    private ImageView roomWindow;
    private ImageView roomBowl;
    private ImageView roomBall;
    /** 見つけてきた小物（{@link RoomItems.Item} の順）と、だるまを載せる棚 */
    private View[] roomItems;
    private View roomShelf;
    /** 吹き出しが長い分だけ部屋を高くした量（px）。まだ決めていないときは -1。 */
    private int roomExtra = -1;
    private LinearLayout diaryHeader;
    private boolean diaryCaptionFits = true;
    private ImageView petFace;
    private ImageView petBlanket;
    private TextView petText;
    private TextView diaryTitle;
    private TextView diaryEmpty;
    private ScrollView diaryScroll;
    private LinearLayout diaryRows;
    /** 4 枠のボタン。左上（添字 0）は WakeSleepButton で種別が決まる */
    private final List<ButtonCell> cells = new ArrayList<>();

    private CareEventRepository careEventRepository;
    private DeviceRepository deviceRepository;
    private RoutineRepository routineRepository;
    private PetRepository petRepository;
    private PetStore petStore;
    private UsageLogRepository usageLogRepository;
    private PromptStore promptStore;
    private PetPromptScheduler promptScheduler;
    private ListenerRegistration todayListener;
    private ListenerRegistration routineListener;
    private ListenerRegistration petListener;
    /** 購読している「今日」。日付が変わったら購読し直す */
    private LocalDate subscribedDate;

    /** 家族が設定した生活リズム。未設定なら既定値 */
    private Routines routines = Routines.defaults();
    private PetSpecies species = PetSpecies.DEFAULT;
    private PetLook look = PetLook.of(species, false);
    /** 成長ポイントの合計（サーバーが数えた値） */
    private long growthPoints = 0;
    /** 取り消した直後は、減った点数が届くまで育てない */
    private boolean growthOnHold = false;
    private boolean started = false;
    /** 選ぶ画面を出すのは、この画面を開いているあいだに 1 回だけ（決めずに戻れるように） */
    private boolean askedToChoose = false;
    private PetStateCalculator petStateCalculator = new PetStateCalculator(routines);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = this::onClockTick;
    private final Runnable clearThanks = this::endThanks;
    private final Runnable revealHatched = this::revealHatched;
    private final Runnable hideUndo = this::hideUndo;
    /** 「ありがとう」表示中は購読の再描画で上書きしない */
    private boolean showingThanks = false;
    /** 直前のタップ（10 秒間だけ取り消せる） */
    private Undo pendingUndo;

    /** 当日に記録済みの枠（購読結果、またはデモモードの端末内記録） */
    private final Set<String> recordedToday = new HashSet<>();
    /** 当日の記録の時刻（表示用）。枠の識別子 → "H:mm"。デモモードでは端末内の値 */
    private final Map<String, String> recordedTimes = new HashMap<>();
    /** 当日の記録の時刻（ミリ秒）。起床／就寝のどちらを最後に押したかを決めるのに使う */
    private final Map<String, Long> recordedAtMillis = new HashMap<>();
    /** 当日の記録そのもの（取り消しで前の時刻に戻すため）。デモモードでは空 */
    private final Map<String, CareEventRepository.CareEvent> eventsBySlot = new HashMap<>();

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
        petRepository = PetRepository.create(this);
        petStore = new PetStore(this, careEventRepository == null ? null : careEventRepository.getGroupId());
        askedToChoose = savedInstanceState != null && savedInstanceState.getBoolean(STATE_ASKED_TO_CHOOSE);
        promptStore = new PromptStore(this);
        promptScheduler = new PetPromptScheduler(this);

        dateText = findViewById(R.id.date_text);
        petPanel = findViewById(R.id.pet_panel);
        roomFloor = findViewById(R.id.room_floor);
        roomRug = findViewById(R.id.room_rug);
        roomWindow = findViewById(R.id.room_window);
        roomBowl = findViewById(R.id.room_bowl);
        roomBall = findViewById(R.id.room_ball);
        roomItems = new View[] {
                findViewById(R.id.room_item_flower),
                findViewById(R.id.room_item_wind_chime),
                findViewById(R.id.room_item_daruma),
                findViewById(R.id.room_item_top),
                findViewById(R.id.room_item_lucky_cat),
                findViewById(R.id.room_item_cushion),
        };
        roomShelf = findViewById(R.id.room_item_shelf);
        petFace = findViewById(R.id.pet_face);
        petBlanket = findViewById(R.id.pet_blanket);
        petText = findViewById(R.id.pet_text);
        diaryTitle = findViewById(R.id.diary_title);
        diaryEmpty = findViewById(R.id.diary_empty);
        diaryScroll = findViewById(R.id.diary_scroll);
        diaryRows = findViewById(R.id.diary_rows);

        showPet(petStore.species());
        dateText.setText(LocalDate.now().format(DATE_FORMAT));

        findViewById(R.id.about_button).setOnClickListener(view ->
                startActivity(new Intent(this, ConsentActivity.class)
                        .putExtra(ConsentActivity.EXTRA_READ_ONLY, true)
                        .putExtra(ConsentActivity.EXTRA_ELDER_TOOLS, true)));

        bindCareButton(R.id.care_toggle, null);
        bindCareButton(R.id.care_meal, CareType.MEAL);
        bindCareButton(R.id.care_walk, CareType.WALK);
        bindCareButton(R.id.care_medicine, CareType.MEDICINE);

        renderDiary();
        renderButtons();
        renderPet();
        fitLargeText();
        applyDebugPoints();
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
        started = true;
        if (petStore.egg() && (growthPoints > 0 || !recordedToday.isEmpty())) {
            // 選ぶ前からお世話をしていた人には、卵を出さずにその子を見せる
            petStore.markHatched();
        }
        showPet(petStore.species());
        subscribePet();
        subscribeToday();
        subscribeRoutines();
        handler.postDelayed(clockTick, CLOCK_TICK_MS);
        if (usageLogRepository != null && careEventRepository != null) {
            usageLogRepository.appOpened(careEventRepository.getGroupId());
        }
        // サーバーの確認判定が本人の端末と同じタイムゾーンで行われるようにする
        GroupRepository groups = GroupRepository.create(this);
        if (groups != null && careEventRepository != null) {
            groups.syncPersonalGroupTimezone();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ASKED_TO_CHOOSE, askedToChoose);
    }

    // ── 選んだペットと成長 ──

    /** 選んだ種類と成長を購読する。デモモードでは端末の控えだけを使う。 */
    private void subscribePet() {
        if (petRepository == null) {
            if (petStore.species() == null) {
                askToChoose();
            }
            return;
        }
        if (petListener != null) {
            return;
        }
        petListener = petRepository.listen(new PetRepository.Listener() {
            @Override
            public void onSpecies(PetSpecies value) {
                petStore.saveSpecies(value);
                showPet(value);
                renderPet();
            }

            @Override
            public void onNotChosen() {
                PetSpecies chosen = petStore.species();
                if (chosen == null) {
                    askToChoose();
                } else if (!askedToChoose) {
                    // 端末では選んだのに届いていない。送り直す（拒否されても 1 回だけ）
                    askedToChoose = true;
                    petRepository.saveSpecies(chosen);
                }
            }

            @Override
            public void onPoints(long points) {
                growthPoints = points;
                growthOnHold = false;
                if (points > 0) {
                    hatchIfEgg();
                }
                growIfReady();
                giftIfReady();
                renderPet();
            }
        });
    }

    private void askToChoose() {
        if (!askedToChoose) {
            askedToChoose = true;
            startActivity(new Intent(this, ChoosePetActivity.class));
        }
    }

    /** 見せるペットを替える（null なら既定の子）。名前の出る所も合わせる。 */
    /**
     * 文字を大きくした端末や幅の狭い端末で、画面が崩れないようにする。
     * どれも文言ではなく幅で決まるので、吹き出しの言葉が変わってもボタンの位置は動かない。
     */
    private void fitLargeText() {
        petPanel.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            if (roomExtra < 0 || r - l != or - ol) {
                view.post(this::fitRoomToBubble);
            }
        });
        TextView title = findViewById(R.id.header_title);
        float titleSize = title.getTextSize();
        title.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            float need = title.getPaint().measureText(title.getText().toString());
            int room = r - l;
            // 題名は 1 行に収める。入らないときだけ小さくする（もとの 6 割まで）
            if (room > 0 && need > room) {
                float size = Math.max(titleSize * 0.6f, title.getTextSize() * room / need * 0.98f);
                if (size < title.getTextSize()) {
                    title.post(() -> title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size));
                }
            }
        });
        diaryHeader = findViewById(R.id.diary_header);
        diaryHeader.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> view.post(this::fitDiaryHeader));
    }

    /**
     * 吹き出しが 3 行以上になる端末では、その分だけ部屋を高くし、壁の物（窓・ふうりん・棚）を下げる。
     * そうしないと、吹き出しが棚の小物やペットの顔を隠す。
     */
    private void fitRoomToBubble() {
        int width = petPanel.getWidth();
        if (width == 0) {
            return;
        }
        // 吹き出しと同じ書式の TextView で高さを測る（行の高さの計算を、画面に出る物とそろえるため）
        TextView probe = new TextView(this);
        // 画面に付けない TextView は、レイアウトの指定が無いと 2 回目の setText で落ちる
        probe.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        probe.setTextSize(TypedValue.COMPLEX_UNIT_PX, petText.getTextSize());
        probe.setTypeface(petText.getTypeface());
        probe.setLineSpacing(petText.getLineSpacingExtra(), petText.getLineSpacingMultiplier());
        probe.setPadding(petText.getPaddingLeft(), petText.getPaddingTop(),
                petText.getPaddingRight(), petText.getPaddingBottom());
        int widthSpec = View.MeasureSpec.makeMeasureSpec(
                Math.max(1, Math.min(dp(322), width - dp(28))), View.MeasureSpec.AT_MOST);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        int tallest = 0;
        for (int words : BUBBLE_LONGEST) {
            probe.setText(words);
            probe.measure(widthSpec, heightSpec);
            tallest = Math.max(tallest, probe.getMeasuredHeight());
        }
        int bottom = dp(8) + tallest;
        int extra = Math.max(0, bottom - dp(BUBBLE_ROOM_DP));
        // 日記（「とりけす」が出る場所）を押しつぶさない。日記に残す高さを先に取り、余った分だけ部屋を高くする
        int diarySpace = diaryScroll.getHeight() + Math.max(roomExtra, 0);
        extra = Math.min(extra, Math.max(0, diarySpace - diaryReserve()));
        if (extra == roomExtra) {
            return;
        }
        roomExtra = extra;
        ViewGroup.LayoutParams params = petPanel.getLayoutParams();
        params.height = getResources().getDimensionPixelSize(R.dimen.room_height) + extra;
        petPanel.setLayoutParams(params);
        roomWindow.setTranslationY(extra);
        roomShelf.setTranslationY(extra);
        roomItems[RoomItems.Item.WIND_CHIME.ordinal()].setTranslationY(extra);
        roomItems[RoomItems.Item.DARUMA.ordinal()].setTranslationY(extra);
        roomItems[RoomItems.Item.LUCKY_CAT.ordinal()].setTranslationY(extra);
    }

    /** 部屋を高くしても日記に残す高さ（px）。いちばん新しい 1 行（文 2 行まで）と、その下の「とりけす」が見える分。 */
    private int diaryReserve() {
        float line = diaryTitle.getTextSize() * 1.35f;
        float scale = getResources().getConfiguration().fontScale;
        return Math.round(line * 2 + dp(20) + (scale > 1.1f ? dp(50) * Math.min(scale, 1.3f) : 0));
    }

    /** 日記の見出しと「◯◯が書きました」が 1 行に入らないときは、「◯◯が書きました」を出さない（飾りなので）。 */
    private void fitDiaryHeader() {
        TextView caption = findViewById(R.id.diary_caption);
        int width = diaryHeader.getWidth();
        if (width == 0) {
            return;
        }
        float need = diaryTitle.getPaint().measureText(diaryTitle.getText().toString())
                + caption.getPaint().measureText(caption.getText().toString()) + dp(8);
        boolean fits = need <= width;
        caption.setVisibility(!fits ? View.GONE : petStore.egg() ? View.INVISIBLE : View.VISIBLE);
        if (fits == diaryCaptionFits) {
            return;
        }
        diaryCaptionFits = fits;
        // 見出しの高さが変わると日記の高さも変わるので、部屋の高さを決め直す
        diaryHeader.post(this::fitRoomToBubble);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showPet(PetSpecies value) {
        species = value == null ? PetSpecies.DEFAULT : value;
        look = PetLook.of(species, petStore.grown());
        String name = getString(look.name);
        diaryTitle.setText(getString(R.string.diary_title, name));
        TextView caption = findViewById(R.id.diary_caption);
        caption.setText(getString(R.string.diary_caption, name));
        caption.setVisibility(!diaryCaptionFits ? View.GONE : petStore.egg() ? View.INVISIBLE : View.VISIBLE);
        diaryEmpty.setText(getString(petStore.egg() ? R.string.pet_egg_diary : R.string.diary_empty, name));
    }

    /** 最初のお世話で生まれる。お知らせから記録したときは、次に開いたときに生まれる。 */
    private void hatchIfEgg() {
        if (!started || !petStore.egg()) {
            return;
        }
        petStore.markHatched();
        showPet(species);
        showingThanks = true;
        handler.removeCallbacks(clearThanks);
        petFace.setImageResource(PetLook.eggOf(species));
        petBlanket.setVisibility(View.INVISIBLE);
        petText.setText(R.string.pet_hatching);
        ObjectAnimator.ofFloat(petFace, View.ROTATION, 0f, -9f, 9f, -9f, 9f, 0f).setDuration(HATCH_SHAKE_MS).start();
        handler.postDelayed(revealHatched, HATCH_SHAKE_MS);
    }

    private void revealHatched() {
        celebrate(R.string.pet_hatched);
    }

    /** うれしい顔で現れて、名前を言う（生まれたとき・育ったとき）。 */
    private void celebrate(@StringRes int words) {
        showingThanks = true;
        petFace.setImageResource(look.happy);
        petBlanket.setVisibility(View.INVISIBLE);
        petText.setText(getString(words, getString(look.name)));
        petText.announceForAccessibility(petText.getText());
        petFace.setScaleX(0.6f);
        petFace.setScaleY(0.6f);
        petFace.animate().scaleX(1f).scaleY(1f).setDuration(900L).setInterpolator(new OvershootInterpolator()).start();
        handler.removeCallbacks(clearThanks);
        handler.postDelayed(clearThanks, GREW_DURATION_MS);
    }

    /**
     * 点数が足りていれば育てる。「とりけす」で点が戻るかもしれないあいだと、
     * 「ありがとう」の表示中は待つ（それぞれが終わったときに、もう一度呼ばれる）。
     */
    private void growIfReady() {
        if (!started || petStore.grown() || pendingUndo != null || growthOnHold || showingThanks
                || stage() != PetGrowth.Stage.GROWN) {
            return;
        }
        petStore.markGrown();
        showPet(species);
        celebrate(R.string.pet_grew);
    }

    /**
     * 点数が届いていれば、小物を部屋に置く（決定 D9）。待つ条件は {@link #growIfReady} と同じで、
     * 育つ演出と重なったときは、それが終わってから置く。一度置いた小物は点が戻っても片づけない。
     */
    private void giftIfReady() {
        if (!started || petStore.egg() || pendingUndo != null || growthOnHold || showingThanks) {
            return;
        }
        int have = petStore.items();
        int found = RoomItems.countFor(growthPoints);
        if (found <= have) {
            return;
        }
        petStore.saveItems(found);
        renderItems();
        for (int i = have; i < found; i++) {
            View item = roomItems[i];
            item.setScaleX(0f);
            item.setScaleY(0f);
            item.animate().scaleX(1f).scaleY(1f).setDuration(700L).setInterpolator(new OvershootInterpolator()).start();
        }
        celebrate(R.string.pet_gift);
    }

    /** 見つけた小物だけを部屋に出す。ざぶとんがあるときは、白い敷物と入れ替える。 */
    private void renderItems() {
        int count = petStore.items();
        for (RoomItems.Item item : RoomItems.Item.values()) {
            roomItems[item.ordinal()].setVisibility(RoomItems.has(count, item) ? View.VISIBLE : View.GONE);
        }
        roomShelf.setVisibility(RoomItems.has(count, RoomItems.Item.DARUMA) ? View.VISIBLE : View.GONE);
        roomRug.setVisibility(RoomItems.has(count, RoomItems.Item.CUSHION) ? View.INVISIBLE : View.VISIBLE);
    }

    private PetGrowth.Stage stage() {
        return PetGrowth.stageOf(growthPoints, isDebuggable() ? petStore.growPoints() : PetGrowth.GROW_POINTS);
    }

    private boolean isDebuggable() {
        return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    private void applyDebugPoints() {
        if (isDebuggable() && getIntent().hasExtra(EXTRA_DEBUG_POINTS)) {
            growthPoints = getIntent().getIntExtra(EXTRA_DEBUG_POINTS, 0);
        }
    }

    /** 家族の設定した生活リズムを購読し、ペット状態の判定とボタンの枠の選び方に使う。 */
    private void subscribeRoutines() {
        if (routineRepository == null || careEventRepository == null || routineListener != null) {
            return;
        }
        routineListener = routineRepository.listen(careEventRepository.getGroupId(),
                new RoutineRepository.Listener() {
                    @Override
                    public void onChanged(Routines value) {
                        routines = value;
                        petStateCalculator = new PetStateCalculator(routines);
                        renderButtons();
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
                showWords(R.string.pet_retry);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        dateText.setText(LocalDate.now().format(DATE_FORMAT));
        heartbeat();
        renderButtons();
        growIfReady();
        giftIfReady();
        renderPet();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // デバッグの固定時刻を差し替えて描き直す（既に開いている画面に届いたとき）
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            debugTime = RoutineSchedule.parseTime(intent.getStringExtra(EXTRA_DEBUG_TIME));
            applyDebugPoints();
            showPet(petStore.species());
            renderButtons();
            renderPet();
        }
    }

    @Override
    protected void onStop() {
        started = false;
        if (petListener != null) {
            petListener.remove();
            petListener = null;
        }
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
        handler.removeCallbacks(revealHatched);
        handler.removeCallbacks(hideUndo);
        showingThanks = false;
        hideUndo();
        super.onStop();
    }

    /** @param fixedType ボタンの種別。null なら左上の切り替えボタン（時刻で おはよう／おやすみ） */
    private void bindCareButton(int includeId, CareType fixedType) {
        View cell = findViewById(includeId);
        ButtonCell views = new ButtonCell(cell.findViewById(R.id.care_button), cell.findViewById(R.id.care_time), fixedType);
        views.button.setOnClickListener(view -> recordCare(views.typeAt(latestWakeSleep())));
        cells.add(views);
    }

    private void recordCare(CareType type) {
        // 起床・おやすみは押すたびに次の枠（昼寝も記録できる）。ほかは時刻で枠を選び、
        // 1 時間以上あけて押せば次の記録（食べるたびに記録できる）
        String slotKey = type == CareType.WAKE || type == CareType.SLEEP
                ? WakeSleepButton.nextSlotKey(type, recordedToday)
                : routines.recordKey(type, now(), recordedAt());
        String label = labelFor(type);
        pendingUndo = new Undo(type, slotKey, LocalDate.now(), eventsBySlot.get(slotKey), recordedTimes.get(slotKey),
                recordedAtMillis.get(slotKey));
        if (petStore.egg()) {
            hatchIfEgg();
        } else {
            showThanks(type);
        }
        showUndo();

        if (careEventRepository == null) {
            // デモモード: 端末内だけで表示する
            recordedToday.add(slotKey);
            recordedTimes.put(slotKey, now().format(TIME_FORMAT));
            recordedAtMillis.put(slotKey, System.currentTimeMillis());
            renderDiary();
            renderButtons();
            renderPet();
            return;
        }

        // 表示の更新は購読側（listenToday）が行う。ここでは本当の失敗だけを知らせる
        // （保存できなかったタップは取り消すものが無いので「とりけす」も下げる）
        careEventRepository.saveCareEvent(type, slotKey, label)
                .addOnFailureListener(this, error -> {
                    hideUndo();
                    showWords(R.string.pet_retry);
                });
        heartbeat();
    }

    /** 「とりけす」: 直前のタップを無かったことにする（新しい記録は消し、時刻の更新は前に戻す）。 */
    private void undoLast() {
        Undo undo = pendingUndo;
        growthOnHold = true;
        hideUndo();
        if (undo == null) {
            return;
        }
        handler.removeCallbacks(clearThanks);
        showingThanks = false;
        showWords(R.string.pet_undone);

        if (careEventRepository == null) {
            if (undo.previousTime == null) {
                recordedToday.remove(undo.slotKey);
                recordedTimes.remove(undo.slotKey);
                recordedAtMillis.remove(undo.slotKey);
            } else {
                recordedTimes.put(undo.slotKey, undo.previousTime);
                recordedAtMillis.put(undo.slotKey, undo.previousAtMillis);
            }
            renderDiary();
            renderButtons();
            renderPet();
            return;
        }
        careEventRepository.undo(undo.type, undo.slotKey, undo.previous, undo.localDate)
                .addOnFailureListener(this, error -> showWords(R.string.pet_retry));
    }

    /** 「とりけす」を、いま記録した日記の行に 10 秒だけ添える（行は購読の反映で描かれる）。 */
    private void showUndo() {
        handler.removeCallbacks(hideUndo);
        handler.postDelayed(hideUndo, UNDO_WINDOW_MS);
        renderDiary();
        // 下の方を読んでいても、いま押した行（いちばん上）が見えるように戻す
        diaryScroll.scrollTo(0, 0);
    }

    private void hideUndo() {
        handler.removeCallbacks(hideUndo);
        if (pendingUndo != null) {
            pendingUndo = null;
            renderDiary();
            growIfReady();
            giftIfReady();
        }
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
            recordedAtMillis.clear();
            eventsBySlot.clear();
            dateText.setText(LocalDate.now().format(DATE_FORMAT));
            subscribeToday();
        }
        // ごはんの枠は時刻で移るので、ボタンも描き直す
        renderButtons();
        renderPet();
        handler.postDelayed(clockTick, CLOCK_TICK_MS);
    }

    // ── ペットと部屋 ──

    /** お世話直後の「ありがとう」。行動ごとの言葉で、数秒後に通常の状態表示へ戻す。 */
    private void showThanks(CareType type) {
        handler.removeCallbacks(clearThanks);
        handler.removeCallbacks(revealHatched);
        showingThanks = true;
        if (type == CareType.SLEEP) {
            // おやすみは「うれしい」ではなく、眠り表情のまま毛布をかける
            petFace.setImageResource(look.sleeping);
            petBlanket.setVisibility(View.VISIBLE);
        } else {
            petFace.setImageResource(look.happy);
            petBlanket.setVisibility(View.INVISIBLE);
        }
        petText.setText(thanksFor(type));
        handler.postDelayed(clearThanks, THANKS_DURATION_MS);
    }

    /** 保存できなかったとき・取り消したときも、エラー表示ではなくペットの言葉で伝える。 */
    private void showWords(@StringRes int words) {
        handler.removeCallbacks(clearThanks);
        handler.removeCallbacks(revealHatched);
        showingThanks = true;
        petFace.setImageResource(petStore.egg() ? PetLook.eggOf(species) : look.normal);
        petBlanket.setVisibility(View.INVISIBLE);
        petText.setText(words);
        handler.postDelayed(clearThanks, THANKS_DURATION_MS);
    }

    private void endThanks() {
        showingThanks = false;
        growIfReady();
        giftIfReady();
        renderPet();
    }

    /** 表示に使う現在時刻。デバッグの固定時刻があればそれ */
    private LocalTime now() {
        return debugTime != null ? debugTime : LocalTime.now();
    }

    /** 今日最後に押した起床／就寝の種別。無ければ null（左上のボタンの文言と、寝ているかの判定に使う） */
    private CareType latestWakeSleep() {
        CareType latest = null;
        long best = Long.MIN_VALUE;
        for (String key : recordedToday) {
            SlotKey parsed = SlotKey.parse(key);
            if (parsed == null || (parsed.getType() != CareType.WAKE && parsed.getType() != CareType.SLEEP)) {
                continue;
            }
            long millis = recordedMillis(key);
            if (millis > best) {
                best = millis;
                latest = parsed.getType();
            }
        }
        return latest;
    }

    /** 押した時刻の比較用の値 */
    private long recordedMillis(String key) {
        Long at = recordedAtMillis.get(key);
        return at != null ? at : (long) CareTypeUi.minutesOf(recordedTimes.get(key)) * 60_000L;
    }

    /** いま寝ているか（最後に押したのが「おやすみ」） */
    private boolean asleep() {
        return latestWakeSleep() == CareType.SLEEP;
    }

    /** 当日の記録の時刻（枠の識別子 → 押した時刻）。どの識別子に記録するかの判断に使う */
    private Map<String, LocalTime> recordedAt() {
        Map<String, LocalTime> map = new HashMap<>();
        for (String key : recordedToday) {
            Long millis = recordedAtMillis.get(key);
            LocalTime at = millis != null
                    ? java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
                    : null;
            if (at == null) {
                int minutes = CareTypeUi.minutesOf(recordedTimes.get(key));
                at = minutes == Integer.MAX_VALUE ? LocalTime.MIDNIGHT : LocalTime.ofSecondOfDay(minutes * 60L);
            }
            map.put(key, at);
        }
        return map;
    }

    /** 記録と時刻からペットの状態と部屋（時間帯・小物）を決めて描く。 */
    private void renderPet() {
        LocalTime now = now();
        renderRoom(TimeOfDay.from(now));
        PetState state = petStateCalculator.calculate(now, recordedToday, asleep());
        // 器は、今日ごはんを食べていて空腹でなければ満たされている
        boolean mealDone = PetStateCalculator.recordedType(recordedToday, CareType.MEAL) && state != PetState.HUNGRY;
        roomBowl.setImageResource(mealDone ? R.drawable.bowl_full : R.drawable.bowl_empty);
        roomBall.setVisibility(PetStateCalculator.recordedType(recordedToday, CareType.WALK) ? View.VISIBLE : View.INVISIBLE);
        renderItems();
        if (showingThanks) {
            return;
        }
        if (petStore.egg()) {
            petFace.setImageResource(PetLook.eggOf(species));
            petBlanket.setVisibility(View.INVISIBLE);
            petText.setText(R.string.pet_egg);
            return;
        }
        switch (state) {
            case HUNGRY:
                petFace.setImageResource(look.hungry);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(R.string.pet_hungry);
                break;
            case SLEEPING:
                petFace.setImageResource(look.sleeping);
                petBlanket.setVisibility(View.VISIBLE);
                petText.setText(R.string.pet_sleeping);
                break;
            case WAKING:
                petFace.setImageResource(look.normal);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(R.string.pet_wake);
                break;
            case NORMAL:
            default:
                petFace.setImageResource(look.normal);
                petBlanket.setVisibility(View.INVISIBLE);
                petText.setText(!petStore.grown() && stage() == PetGrowth.Stage.SOON
                        ? R.string.pet_soon : R.string.pet_waiting);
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
        recordedAtMillis.clear();
        eventsBySlot.clear();
        for (CareEventRepository.CareEvent event : events) {
            recordedToday.add(event.getSlotKey());
            recordedTimes.put(event.getSlotKey(), formatEventTime(event.getOccurredAt()));
            if (event.getOccurredAt() != null) {
                recordedAtMillis.put(event.getSlotKey(), event.getOccurredAt().toDate().getTime());
            }
            eventsBySlot.put(event.getSlotKey(), event);
        }
        if (!events.isEmpty()) {
            hatchIfEgg();
        }
        // アラーム受信時に「今日は記録済みか」「寝ているか」を判断するための写し
        promptStore.saveRecordedToday(recordedToday, asleep());
        renderDiary();
        renderButtons();
        renderPet();
    }

    /** 記録済みのボタンは白地・紺の縁にし、右上に時刻を添える（色だけに頼らない）。 */
    private void renderButtons() {
        int ink = ContextCompat.getColor(this, R.color.ink);
        int white = ContextCompat.getColor(this, R.color.white);
        LocalTime now = now();
        CareType latest = latestWakeSleep();
        Map<String, LocalTime> recordedAt = recordedAt();
        for (ButtonCell cell : cells) {
            CareType type = cell.typeAt(latest);
            // 左上は押すたびに文言が入れ替わるので、白地（記録済み）にはしない。記録は日記の行で分かる。
            // ほかは「いま押すと時刻の更新になる」あいだだけ白地（1 時間を過ぎると紺に戻り、次の記録になる）
            boolean toggle = cell.fixedType == null;
            String slotKey = toggle ? null : routines.recordKey(type, now, recordedAt);
            boolean done = !toggle && recordedToday.contains(slotKey);
            String at = toggle ? null : recordedTimes.get(slotKey);
            String label = labelFor(type);
            cell.button.setText(label);
            cell.button.setIconResource(CareTypeUi.iconFor(type));
            cell.button.setBackgroundTintList(ColorStateList.valueOf(done ? white : ink));
            cell.button.setTextColor(done ? ink : white);
            cell.button.setIconTint(ColorStateList.valueOf(done ? ink : white));
            cell.button.setContentDescription(done && at != null
                    ? getString(R.string.care_button_done_description, label, at)
                    : label);
            cell.time.setText(at == null ? "" : at);
            cell.time.setVisibility(done && at != null ? View.VISIBLE : View.GONE);
        }
    }

    /** 「◯◯の日記」。記録を新しい順に、ペット目線の一文で並べる（枠ごとに 1 行）。いま押した行と「とりけす」を必ず見える所に出す。 */
    private void renderDiary() {
        diaryRows.removeAllViews();
        List<String> keys = DiaryOrder.newestFirst(recordedToday, this::recordedMillis);
        diaryEmpty.setVisibility(keys.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (String key : keys) {
            SlotKey slot = SlotKey.parse(key);
            if (slot == null) {
                continue;
            }
            CareType type = slot.getType();
            View row = inflater.inflate(R.layout.item_diary_row, diaryRows, false);
            TextView time = row.findViewById(R.id.row_time);
            ImageView icon = row.findViewById(R.id.row_icon);
            TextView text = row.findViewById(R.id.row_text);
            String at = recordedTimes.get(key);
            time.setText(at == null ? getString(R.string.time_unknown) : at);
            icon.setImageResource(CareTypeUi.iconFor(type));
            icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.ink)));
            tint(icon, CareTypeUi.tintFor(type));
            text.setText(diaryFor(type));
            // いま記録した行にだけ「とりけす」
            boolean undoable = pendingUndo != null && key.equals(pendingUndo.slotKey);
            MaterialButton undo = row.findViewById(R.id.row_undo);
            if (undoable && !undoFitsBeside(time, text, undo)) {
                undo = row.findViewById(R.id.row_undo_below);
            }
            undo.setVisibility(undoable ? View.VISIBLE : View.GONE);
            undo.setOnClickListener(undoable ? v -> undoLast() : null);
            diaryRows.addView(row);
        }
    }

    /**
     * 「とりけす」を文の横に置いても、文に 5 文字分の幅が残るか。
     * 文字を大きくした端末では残らず、文が 1〜2 文字ずつ折れて読めなくなるので、文の下に置く。
     */
    private boolean undoFitsBeside(TextView time, TextView text, MaterialButton undo) {
        int rowWidth = diaryRows.getWidth() > 0
                ? diaryRows.getWidth()
                : getResources().getDisplayMetrics().widthPixels - dp(40);
        int spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        undo.measure(spec, spec);
        float timeWidth = Math.max(dp(44), time.getPaint().measureText(time.getText().toString()));
        // 行の左右の余白 24、時刻の右 8、絵 30、文の左 10、ボタンの左 8
        float left = rowWidth - dp(24 + 8 + 30 + 10 + 8) - timeWidth - undo.getMeasuredWidth();
        return left >= text.getTextSize() * 5;
    }

    // ── 種別ごとの文言 ──

    /** ボタンの文言はペットへの声かけ。CareType の id（wake など）は変えない */
    private String labelFor(CareType type) {
        switch (type) {
            case WAKE:
                return getString(R.string.care_wake);
            case MEAL:
                return getString(R.string.care_meal);
            case WALK:
                return getString(R.string.care_walk);
            case MEDICINE:
                return getString(R.string.care_medicine);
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
            case MEDICINE:
                return R.string.thanks_medicine;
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
            case MEDICINE:
                return R.string.diary_medicine;
            case SLEEP:
            default:
                return R.string.diary_sleep;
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

    // ── 補助 ──

    /** お世話ボタン 1 枠。fixedType が null なら おはよう／おやすみ を交互に出す（WakeSleepButton） */
    private static final class ButtonCell {
        final MaterialButton button;
        final TextView time;
        final CareType fixedType;

        ButtonCell(MaterialButton button, TextView time, CareType fixedType) {
            this.button = button;
            this.time = time;
            this.fixedType = fixedType;
        }

        CareType typeAt(CareType latestWakeSleep) {
            return fixedType != null ? fixedType : WakeSleepButton.resolve(latestWakeSleep);
        }
    }

    /** 直前のタップの取り消しに必要な情報 */
    private static final class Undo {
        final CareType type;
        final String slotKey;
        /** 押した日（0 時をまたいで取り消しても、押した日のドキュメントを戻す） */
        final LocalDate localDate;
        /** タップ前にあった記録（無ければ null → 取り消しは削除）。購読が最後に返した状態なので、
         *  連続タップでは「直前のタップの前」に戻る（直前のタップだけを取り消す、の意味） */
        final CareEventRepository.CareEvent previous;
        /** デモモード用: タップ前の表示時刻とミリ秒 */
        final String previousTime;
        final Long previousAtMillis;

        Undo(CareType type, String slotKey, LocalDate localDate, CareEventRepository.CareEvent previous,
             String previousTime, Long previousAtMillis) {
            this.type = type;
            this.slotKey = slotKey;
            this.localDate = localDate;
            this.previous = previous;
            this.previousTime = previousTime;
            this.previousAtMillis = previousAtMillis;
        }
    }
}
