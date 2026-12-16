package jp.ac.example.virtualpetwatch.ui.elder;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import java.util.EnumMap;
import java.util.Map;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.data.PetRepository;
import jp.ac.example.virtualpetwatch.domain.PetSpecies;

/**
 * いっしょにくらす子を 6 種から選ぶ（初回だけ）。
 *
 * <p>絵を押すと選んだ印が付き、下のボタンで決める。毎日の記録と違って一度きりなので、
 * 押し間違いで決まらないよう 2 段階にしている。決めずに戻っても、きなこたで使い続けられる。
 */
public class ChoosePetActivity extends AppCompatActivity {

    private static final String STATE_SELECTED = "selected";

    private final Map<PetSpecies, View> cards = new EnumMap<>(PetSpecies.class);
    private PetSpecies selected;
    private Button decide;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_choose_pet);
        decide = findViewById(R.id.decide_button);
        decide.setOnClickListener(view -> decide());

        LinearLayout rows = findViewById(R.id.pet_rows);
        LinearLayout row = null;
        for (PetSpecies species : PetSpecies.values()) {
            if (row == null || row.getChildCount() == 2) {
                row = new LinearLayout(this);
                row.setBaselineAligned(false);
                rows.addView(row);
            }
            row.addView(card(species, row));
        }
        select(savedInstanceState == null ? null : PetSpecies.fromId(savedInstanceState.getString(STATE_SELECTED)));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED, selected == null ? null : selected.getId());
    }

    private View card(PetSpecies species, LinearLayout parent) {
        View card = getLayoutInflater().inflate(R.layout.item_pet_choice, parent, false);
        PetLook look = PetLook.of(species, false);
        ((ImageView) card.findViewById(R.id.choice_image)).setImageResource(look.normal);
        ((TextView) card.findViewById(R.id.choice_name)).setText(look.name);
        ((TextView) card.findViewById(R.id.choice_kind)).setText(kindOf(species));
        card.setOnClickListener(view -> select(species));
        cards.put(species, card);
        return card;
    }

    private void select(PetSpecies species) {
        selected = species;
        for (Map.Entry<PetSpecies, View> entry : cards.entrySet()) {
            // 枠の色だけに頼らず、印も出す。読み上げには選択状態が伝わる
            boolean on = entry.getKey() == species;
            entry.getValue().setSelected(on);
            entry.getValue().findViewById(R.id.choice_check).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
        decide.setEnabled(species != null);
        decide.setText(species == null
                ? getString(R.string.choose_pet_none)
                : getString(R.string.choose_pet_decide, getString(PetLook.of(species, false).name)));
    }

    private void decide() {
        if (selected == null) {
            return;
        }
        GroupRepository groups = GroupRepository.create(this);
        PetStore store = new PetStore(this, groups == null ? null : groups.getUid());
        store.saveSpecies(selected);
        // はじめは卵。もうお世話を始めている人には、PetActivity が卵を出さない
        store.layEgg();
        PetRepository repository = PetRepository.create(this);
        if (repository != null) {
            // 通信できなくても待たせない。届かなかったときは PetActivity が控えから送り直す
            repository.saveSpecies(selected);
        }
        finish();
    }

    private static @StringRes int kindOf(PetSpecies species) {
        switch (species) {
            case MOCHINOSUKE:
                return R.string.pet_kind_mochinosuke;
            case CHANOMARU:
                return R.string.pet_kind_chanomaru;
            case YUZUPI:
                return R.string.pet_kind_yuzupi;
            case SHIZUPO:
                return R.string.pet_kind_shizupo;
            case HANAMOKO:
                return R.string.pet_kind_hanamoko;
            case KINAKOTA:
            default:
                return R.string.pet_kind_kinakota;
        }
    }
}
