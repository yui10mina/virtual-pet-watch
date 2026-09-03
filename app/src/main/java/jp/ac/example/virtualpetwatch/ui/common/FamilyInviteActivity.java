package jp.ac.example.virtualpetwatch.ui.common;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.InviteRepository;

/**
 * 家族グループ画面。高齢者側は招待コードを発行し、家族側はコードで参加する。
 * A-02 で本人用（InviteActivity）と家族用（JoinGroupActivity）に分ける。
 */
public class FamilyInviteActivity extends AppCompatActivity {

    private EditText codeInput;
    private EditText displayNameInput;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button createInviteButton;
    private Button claimInviteButton;
    private InviteRepository inviteRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        inviteRepository = InviteRepository.create(this);
        if (inviteRepository == null) {
            showSetupRequired();
            return;
        }

        setContentView(R.layout.activity_family_invite);
        codeInput = findViewById(R.id.code_input);
        displayNameInput = findViewById(R.id.display_name_input);
        statusText = findViewById(R.id.status_text);
        progressBar = findViewById(R.id.progress);
        createInviteButton = findViewById(R.id.create_invite_button);
        claimInviteButton = findViewById(R.id.claim_invite_button);

        createInviteButton.setOnClickListener(view -> createInvite());
        claimInviteButton.setOnClickListener(view -> claimInvite());
    }

    private void createInvite() {
        setBusy(true);
        inviteRepository.createInvite().addOnCompleteListener(this, task -> {
            setBusy(false);
            if (!task.isSuccessful()) {
                showTaskError(task.getException(), R.string.error_invite_create);
                return;
            }

            String code = task.getResult();
            codeInput.setText(code);
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.invite_clip_label), code));
            }
            statusText.setText(getString(R.string.invite_created, code));
        });
    }

    private void claimInvite() {
        String code = codeInput.getText().toString();
        if (InviteRepository.normalizeCode(code).length() != InviteRepository.INVITE_LENGTH) {
            statusText.setText(R.string.error_invite_code_length);
            return;
        }

        setBusy(true);
        inviteRepository.claimInvite(code, displayNameInput.getText().toString())
                .addOnCompleteListener(this, task -> {
                    setBusy(false);
                    if (!task.isSuccessful()) {
                        showTaskError(task.getException(), R.string.error_invite_claim);
                        return;
                    }
                    statusText.setText(R.string.invite_claimed);
                    setResult(RESULT_OK);
                });
    }

    private void showTaskError(Exception exception, int fallbackRes) {
        if (exception instanceof IllegalArgumentException && exception.getMessage() != null) {
            statusText.setText(exception.getMessage());
            return;
        }
        statusText.setText(fallbackRes);
    }

    private void setBusy(boolean busy) {
        createInviteButton.setEnabled(!busy);
        claimInviteButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void showSetupRequired() {
        setContentView(R.layout.activity_setup_required);
        TextView message = findViewById(R.id.setup_message);
        message.setText(R.string.setup_login_required);
        findViewById(R.id.demo_button).setVisibility(View.GONE);
    }
}
