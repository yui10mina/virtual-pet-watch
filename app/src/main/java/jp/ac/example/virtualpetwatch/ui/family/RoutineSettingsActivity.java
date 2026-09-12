package jp.ac.example.virtualpetwatch.ui.family;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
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
import java.util.List;
import java.util.Map;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.RoutineRepository;
import jp.ac.example.virtualpetwatch.domain.CareType;
import jp.ac.example.virtualpetwatch.domain.RoutineSchedule;

/**
 * 家族が生活リズム（予定時刻・許容遅延・確認の有無・ペットのお願い）を設定する画面。
 *
 * 「予定時刻＋許容遅延を過ぎても記録が無い」ときだけ確認通知が届く。
 * 予定は義務ではなく目安であることを画面の文言で示す。
 */
public class RoutineSettingsActivity extends AppCompatActivity {

    /** 0 分は「待たない」。おやすみの既定値（判定なし）を保存で変えないために含める */
    private static final int[] GRACE_CHOICES = {0, 30, 60, 90, 120, 180, 240};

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

    private final Map<CareType, RowViews> rowViews = new EnumMap<>(CareType.class);
    private final Map<CareType, LocalTime> times = new EnumMap<>(CareType.class);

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

        for (CareType type : CareType.values()) {
            addRow(type);
        }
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
            public void onChanged(Map<CareType, RoutineSchedule> routines) {
                // 初回、または編集していない間はサーバーの最新値を反映する。
                // 編集中だけは他の家族の更新で入力を消さない（保存後に dirty は解除される）。
                if (!loaded || !dirty) {
                    loaded = true;
                    for (Map.Entry<CareType, RoutineSchedule> e : routines.entrySet()) {
                        bindRow(e.getKey(), e.getValue());
                    }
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

    private void addRow(CareType type) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_routine_row, rows, false);
        RowViews views = new RowViews(row);
        views.label.setText(labelFor(type));

        List<String> graceLabels = new ArrayList<>();
        for (int minutes : GRACE_CHOICES) {
            graceLabels.add(getString(R.string.routine_grace_format, minutes));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, graceLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        views.grace.setAdapter(adapter);

        views.time.setOnClickListener(v -> pickTime(type));
        views.enabled.setOnCheckedChangeListener((CompoundButton b, boolean checked) -> {
            views.setEnabledState(checked);
            markDirty();
        });
        views.prompt.setOnCheckedChangeListener((CompoundButton b, boolean checked) -> markDirty());
        views.grace.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                markDirty();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        rowViews.put(type, views);
        rows.addView(row);
    }

    private void bindRow(CareType type, RoutineSchedule schedule) {
        RowViews views = rowViews.get(type);
        if (views == null) {
            return;
        }
        binding = true;
        times.put(type, schedule.getExpectedTime());
        views.time.setText(schedule.expectedTimeText());
        views.grace.setSelection(graceIndexOf(schedule.getGraceMinutes()), false);
        views.enabled.setChecked(schedule.isEnabled());
        views.prompt.setChecked(schedule.isPromptEnabled());
        views.setEnabledState(schedule.isEnabled());
        binding = false;
        dirty = false;
    }

    /** プログラムからの反映中は編集扱いにしない */
    private boolean binding = false;

    private void markDirty() {
        if (!binding) {
            dirty = true;
        }
    }

    private void pickTime(CareType type) {
        LocalTime current = times.getOrDefault(type, RoutineSchedule.defaultFor(type).getExpectedTime());
        new TimePickerDialog(this, (picker, hour, minute) -> {
            LocalTime picked = LocalTime.of(hour, minute);
            times.put(type, picked);
            markDirty();
            RowViews views = rowViews.get(type);
            if (views != null) {
                views.time.setText(String.format("%02d:%02d", hour, minute));
            }
        }, current.getHour(), current.getMinute(), true).show();
    }

    private void save() {
        if (groupId == null || routineRepository == null) {
            return;
        }
        List<RoutineSchedule> schedules = new ArrayList<>();
        for (CareType type : CareType.values()) {
            RowViews views = rowViews.get(type);
            LocalTime time = times.get(type);
            if (views == null || time == null) {
                continue;
            }
            schedules.add(new RoutineSchedule(
                    type,
                    time,
                    GRACE_CHOICES[views.grace.getSelectedItemPosition()],
                    views.enabled.isChecked(),
                    views.prompt.isChecked()));
        }
        setBusy(true);
        statusText.setText("");
        routineRepository.saveAll(groupId, schedules).addOnCompleteListener(this, task -> {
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

    private static final class RowViews {
        final TextView label;
        final Button time;
        final Spinner grace;
        final CompoundButton enabled;
        final CompoundButton prompt;

        RowViews(View row) {
            label = row.findViewById(R.id.routine_label);
            time = row.findViewById(R.id.routine_time);
            grace = row.findViewById(R.id.routine_grace);
            enabled = row.findViewById(R.id.routine_enabled);
            prompt = row.findViewById(R.id.routine_prompt);
        }

        /** 「確認しない」予定は許容遅延の選択を無効にする（お願い通知は独立に使える） */
        void setEnabledState(boolean on) {
            grace.setEnabled(on);
            grace.setAlpha(on ? 1f : 0.5f);
        }
    }
}
