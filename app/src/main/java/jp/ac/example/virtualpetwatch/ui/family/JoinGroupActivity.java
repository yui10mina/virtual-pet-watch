package jp.ac.example.virtualpetwatch.ui.family;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.InviteRepository;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;

/** 家族が招待コードを入力してグループに参加する画面。 */
public class JoinGroupActivity extends AppCompatActivity {

    private EditText codeInput;
    private EditText displayNameInput;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button joinButton;
    private InviteRepository inviteRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        inviteRepository = InviteRepository.create(this);
        if (inviteRepository == null) {
            finish();
            return;
        }

        setContentView(R.layout.activity_join_group);
        codeInput = findViewById(R.id.code_input);
        displayNameInput = findViewById(R.id.display_name_input);
        statusText = findViewById(R.id.status_text);
        progressBar = findViewById(R.id.progress);
        joinButton = findViewById(R.id.join_button);

        joinButton.setOnClickListener(view -> join());
        findViewById(R.id.back_button).setOnClickListener(view -> finish());
    }

    private void join() {
        String code = codeInput.getText().toString();
        if (InviteRepository.normalizeCode(code).length() != InviteRepository.INVITE_LENGTH) {
            statusText.setText(R.string.error_invite_code_length);
            return;
        }

        setBusy(true);
        inviteRepository.claimInvite(code, displayNameInput.getText().toString())
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        AppRouter.routeAndFinish(this);
                        return;
                    }
                    setBusy(false);
                    Exception exception = task.getException();
                    if (exception instanceof IllegalArgumentException && exception.getMessage() != null) {
                        statusText.setText(exception.getMessage());
                    } else {
                        statusText.setText(R.string.error_invite_claim);
                    }
                });
    }

    private void setBusy(boolean busy) {
        joinButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }
}
