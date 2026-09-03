package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.ui.family.JoinGroupActivity;

/**
 * 初回ログイン後の役割選択。
 *
 * 「ペットを育てる」→ 本人として個人グループを作りペット画面へ。
 * 「家族として見守る」→ 招待コード入力画面へ。
 */
public class RoleSelectActivity extends AppCompatActivity {

    private Button elderButton;
    private Button familyButton;
    private ProgressBar progressBar;
    private TextView statusText;
    private GroupRepository groupRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        groupRepository = GroupRepository.create(this);
        if (groupRepository == null) {
            AppRouter.routeAndFinish(this);
            return;
        }

        setContentView(R.layout.activity_role_select);
        elderButton = findViewById(R.id.elder_button);
        familyButton = findViewById(R.id.family_button);
        progressBar = findViewById(R.id.progress);
        statusText = findViewById(R.id.status_text);

        elderButton.setOnClickListener(view -> chooseElder());
        familyButton.setOnClickListener(view -> startActivity(new Intent(this, JoinGroupActivity.class)));
        findViewById(R.id.logout_button).setOnClickListener(view -> logout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 家族として参加して戻ってきた場合は、ここに留まらず振り分け直す
        groupRepository.loadMembership().addOnSuccessListener(this, membership -> {
            if (membership != null) {
                AppRouter.routeAndFinish(this);
            }
        });
    }

    private void chooseElder() {
        setBusy(true);
        groupRepository.ensurePersonalGroup().addOnCompleteListener(this, task -> {
            if (task.isSuccessful()) {
                AppRouter.routeAndFinish(this);
                return;
            }
            setBusy(false);
            statusText.setText(R.string.error_role_elder_setup);
        });
    }

    private void logout() {
        AuthRepository auth = AuthRepository.create(this);
        if (auth != null) {
            auth.signOut();
        }
        AppRouter.routeAndFinish(this);
    }

    private void setBusy(boolean busy) {
        elderButton.setEnabled(!busy);
        familyButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }
}
