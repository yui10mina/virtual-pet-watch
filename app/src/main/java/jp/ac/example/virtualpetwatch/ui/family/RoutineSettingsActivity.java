package jp.ac.example.virtualpetwatch.ui.family;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.ListenerRegistration;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;
import jp.ac.example.virtualpetwatch.domain.Routines;
import jp.ac.example.virtualpetwatch.domain.SlotKey;

/**
 * 家族が生活リズム（予定時刻・許容遅延・確認の有無・ペットのお願い）を設定する画面。
 *
 * 種別ごとにカードを置き、ごはん・おさんぽ・おくすりは時刻の枠を 5 つまで追加できる
 * （起床・おやすみは 1 日 1 回なので 1 つ）。保存時は時刻順に並べ直す（先頭の枠が「1 回目」）。
 * 「予定時刻＋許容遅延を過ぎても記録が無い」ときだけ確認通知が届く。
 * 予定は義務ではなく目安であることを画面の文言で示す。
 */
public class RoutineSettingsActivity extends AppCompatActivity {

    /** 0 分は「待たない」。おやすみの既定値（判定なし）を保存で変えないために含める */
    private static final int[] GRACE_CHOICES = {0, 30, 60, 90, 120, 180, 240};
    /** 「時刻を追加」で置く新しい枠は、最後の枠の何時間後か */
    private static final int NEW_SLOT_HOURS_AFTER = 5;
    private static final CareType[] ORDER = {CareType.WAKE, CareType.MEAL, CareType.MEDICINE, CareType.WALK, CareType.SLEEP};

    private LinearLayout rows;
    private ProgressBar progress;
    private TextView statusText;
    private Button saveButton;

    private GroupRepository groupRepository;
    private RoutineRepository routineRepository;
    private ListenerRegistration listener;
    private String groupId;
    /** この購読で一度値を反映したか（onStop で戻し、復帰時は最新値で作り直す） */
    private boolean loaded = false;
    /** ユーザーが編集中か。編集中は他端末の更新で入力を消さない */
    private boolean dirty = false;
    /** プログラムからの反映中は編集扱いにしない */
    private boolean binding = false;

    private final Map<CareType, TypeCard> cards = new EnumMap<>(CareType.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_routine_settings);

        groupRepository = GroupRepository.create(this);
        routineRepository = RoutineRepository.create(this);
        rows = findViewById(R.id.routine_rows);
        progress = findViewById(R.id.progress);
        statusText = findViewById(R.id.status_text);
        saveButton = findViewById(R.id.save_button);

        saveButton.setOnClickListener(view -> save());
        findViewById(R.id.back_button).setOnClickListener(view -> finish());

        for (CareType type : ORDER) {
            addCard(type);
        }
        bind(Routines.defaults());
        setBusy(true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (groupRepository == null || routineRepository == null) {
            statusText.setText(R.string.family_load_failed);
            return;
        }
        if (groupId != null) {
            subscribe();
            return;
        }
        groupRepository.loadMembership()
                .addOnSuccessListener(this, membership -> {
                    if (membership == null || membership.getGroupId() == null) {
                        statusText.setText(R.string.family_no_group);
                        setBusy(false);
                        return;
                    }
                    groupId = membership.getGroupId();
                    subscribe();
                })
                .addOnFailureListener(this, error -> {
                    statusText.setText(R.string.family_load_failed);
                    setBusy(false);
                });
    }

    @Override
    protected void onStop() {
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        // 復帰時（onStart）は最新のサーバー値で画面を作り直す
        loaded = false;
        super.onStop();
    }

    private void subscribe() {
        if (listener != null) {
            return;
        }
        listener = routineRepository.listen(groupId, new RoutineRepository.Listener() {
            @Override
            public void onChanged(Routines routines) {
                // 初回、または編集していない間はサーバーの最新値を反映する。
                // 編集中だけは他の家族の更新で入力を消さない（保存後に dirty は解除される）。
                if (!loaded || !dirty) {
                    loaded = true;
                    bind(routines);
                    setBusy(false);
                } else {
                    statusText.setText(R.string.routine_remote_changed);
                }
            }

            @Override
            public void onError(Exception error) {
                statusText.setText(R.string.family_load_failed);
                setBusy(false);
            }
        });
    }

    // ── カードと枠の行 ──

    private void addCard(CareType type) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_routine_type, rows, false);
        TypeCard card = new TypeCard(type, view);
        card.label.setText(labelFor(type));
        // お薬だけ注記: 押した時刻だけを記録し、確認のお知らせは押し忘れと飲み忘れを区別できない
        card.note.setVisibility(type == CareType.MEDICINE ? View.VISIBLE : View.GONE);
        card.addButton.setOnClickListener(v -> addSlot(card, null));
        cards.put(type, card);
        rows.addView(view);
    }

    /** サーバーの値で全カードを作り直す。 */
    private void bind(Routines routines) {
        binding = true;
        for (TypeCard card : cards.values()) {
            card.clear();
            for (RoutineSchedule slot : routines.slotsOf(card.type)) {
                addSlot(card, slot);
            }
        }
        binding = false;
        dirty = false;
    }

    /** 枠の行を 1 つ足す。slot が null なら「時刻を追加」（最後の枠の数時間後）。 */
    private void addSlot(TypeCard card, RoutineSchedule slot) {
        if (card.slots.size() >= SlotKey.maxSlotsFor(card.type)) {
            return;
        }
        RoutineSchedule value = slot;
        if (value == null) {
            RoutineSchedule last = card.slots.isEmpty()
                    ? RoutineSchedule.defaultFor(card.type)
                    : card.slots.get(card.slots.size() - 1).toSchedule(card.type, 0);
            LocalTime next = last.getExpectedTime().plusHours(NEW_SLOT_HOURS_AFTER);
            if (next.isBefore(last.getExpectedTime())) {
                next = LocalTime.of(23, 0);
            }
            value = new RoutineSchedule(card.type, next, last.getGraceMinutes(), last.isEnabled(), last.isPromptEnabled());
        }

        View view = LayoutInflater.from(this).inflate(R.layout.item_routine_slot, card.slotContainer, false);
        SlotRow row = new SlotRow(view);
        List<String> graceLabels = new ArrayList<>();
        for (int minutes : GRACE_CHOICES) {
            graceLabels.add(getString(R.string.routine_grace_format, minutes));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, graceLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        row.grace.setAdapter(adapter);

        row.time = value.getExpectedTime();
        row.timeButton.setText(value.expectedTimeText());
        row.grace.setSelection(graceIndexOf(value.getGraceMinutes()), false);
        row.enabled.setChecked(value.isEnabled());
        row.prompt.setChecked(value.isPromptEnabled());
        row.setEnabledState(value.isEnabled());

        row.timeButton.setOnClickListener(v -> pickTime(row));
        row.enabled.setOnCheckedChangeListener((CompoundButton b, boolean checked) -> {
            row.setEnabledState(checked);
            markDirty();
        });
        row.prompt.setOnCheckedChangeListener((CompoundButton b, boolean checked) -> markDirty());
        row.grace.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                markDirty();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        row.removeButton.setOnClickListener(v -> removeSlot(card, row));

        card.slots.add(row);
        card.slotContainer.addView(view);
        card.refresh();
        if (slot == null) {
            markDirty();
        }
    }

    private void removeSlot(TypeCard card, SlotRow row) {
        if (card.slots.size() <= 1) {
            return;
        }
        card.slots.remove(row);
        card.slotContainer.removeView(row.root);
        card.refresh();
        markDirty();
    }

    private void markDirty() {
        if (!binding) {
            dirty = true;
        }
    }

    private void pickTime(SlotRow row) {
        LocalTime current = row.time;
        new TimePickerDialog(this, (picker, hour, minute) -> {
            row.time = LocalTime.of(hour, minute);
            row.timeButton.setText(String.format(Locale.ROOT, "%02d:%02d", hour, minute));
            markDirty();
        }, current.getHour(), current.getMinute(), true).show();
    }

    // ── 保存 ──

    private void save() {
        if (groupId == null || routineRepository == null) {
            return;
        }
        Map<CareType, List<RoutineSchedule>> all = new EnumMap<>(CareType.class);
        for (TypeCard card : cards.values()) {
            List<RoutineSchedule> slots = new ArrayList<>();
            Set<LocalTime> seen = new HashSet<>();
            for (SlotRow row : card.slots) {
                if (!seen.add(row.time)) {
                    statusText.setText(R.string.routine_same_time);
                    return;
                }
                slots.add(row.toSchedule(card.type, 0));
            }
            // 時刻順に並べ、先頭の枠を「1 回目」にする（添字は Routines.of が並びに合わせる）
            slots.sort((a, b) -> a.getExpectedTime().compareTo(b.getExpectedTime()));
            all.put(card.type, slots);
        }
        Routines routines = Routines.of(all);
        setBusy(true);
        statusText.setText("");
        routineRepository.saveAll(groupId, routines).addOnCompleteListener(this, task -> {
            setBusy(false);
            if (task.isSuccessful()) {
                dirty = false;
                statusText.setText(R.string.routine_saved);
            } else {
                statusText.setText(R.string.routine_save_failed);
            }
        });
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        saveButton.setEnabled(!busy);
    }

    private static int graceIndexOf(int minutes) {
        int best = 0;
        for (int i = 0; i < GRACE_CHOICES.length; i++) {
            if (Math.abs(GRACE_CHOICES[i] - minutes) < Math.abs(GRACE_CHOICES[best] - minutes)) {
                best = i;
            }
        }
        return best;
    }

    private String labelFor(CareType type) {
        switch (type) {
            case WAKE:
                return getString(R.string.family_label_wake);
            case MEAL:
                return getString(R.string.care_meal);
            case WALK:
                return getString(R.string.care_walk);
            case MEDICINE:
                return getString(R.string.family_label_medicine);
            case SLEEP:
            default:
                return getString(R.string.care_sleep);
        }
    }

    /** 種別 1 つのカード（見出し、枠の行、「時刻を追加」） */
    private final class TypeCard {
        final CareType type;
        final TextView label;
        final TextView note;
        final LinearLayout slotContainer;
        final Button addButton;
        final List<SlotRow> slots = new ArrayList<>();

        TypeCard(CareType type, View root) {
            this.type = type;
            label = root.findViewById(R.id.routine_label);
            note = root.findViewById(R.id.routine_note);
            slotContainer = root.findViewById(R.id.routine_slots);
            addButton = root.findViewById(R.id.routine_add);
        }

        void clear() {
            slots.clear();
            slotContainer.removeAllViews();
        }

        /** 枠の数に応じて「1回目」の見出しと追加・削除ボタンの表示を揃える。 */
        void refresh() {
            boolean several = slots.size() > 1;
            for (int i = 0; i < slots.size(); i++) {
                SlotRow row = slots.get(i);
                row.ordinal.setText(getString(R.string.routine_slot_ordinal, i + 1));
                row.ordinal.setVisibility(several ? View.VISIBLE : View.GONE);
                row.removeButton.setVisibility(several ? View.VISIBLE : View.GONE);
            }
            addButton.setVisibility(slots.size() < SlotKey.maxSlotsFor(type) ? View.VISIBLE : View.GONE);
        }
    }

    /** 枠 1 つの行 */
    private static final class SlotRow {
        final View root;
        final TextView ordinal;
        final Button timeButton;
        final Spinner grace;
        final CompoundButton enabled;
        final CompoundButton prompt;
        final Button removeButton;
        LocalTime time;

        SlotRow(View root) {
            this.root = root;
            ordinal = root.findViewById(R.id.slot_ordinal);
            timeButton = root.findViewById(R.id.routine_time);
            grace = root.findViewById(R.id.routine_grace);
            enabled = root.findViewById(R.id.routine_enabled);
            prompt = root.findViewById(R.id.routine_prompt);
            removeButton = root.findViewById(R.id.routine_remove);
        }

        RoutineSchedule toSchedule(CareType type, int index) {
            return new RoutineSchedule(type, index, time,
                    GRACE_CHOICES[grace.getSelectedItemPosition()], enabled.isChecked(), prompt.isChecked());
        }

        /** 「確認しない」予定は許容遅延の選択を無効にする（お願い通知は独立に使える） */
        void setEnabledState(boolean on) {
            grace.setEnabled(on);
            grace.setAlpha(on ? 1f : 0.5f);
        }
    }
}
