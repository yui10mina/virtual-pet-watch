package jp.ac.example.virtualpetwatch.ui.elder;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.InviteRepository;

/** 本人（高齢者）が家族に渡す招待コードを発行する画面。 */
public class InviteActivity extends AppCompatActivity {

    private TextView codeText;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button createButton;
    private InviteRepository inviteRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        inviteRepository = InviteRepository.create(this);
        if (inviteRepository == null) {
            finish();
            return;
        }

        setContentView(R.layout.activity_invite);
        codeText = findViewById(R.id.code_text);
        statusText = findViewById(R.id.status_text);
        progressBar = findViewById(R.id.progress);
        createButton = findViewById(R.id.create_invite_button);

        createButton.setOnClickListener(view -> createInvite());
        findViewById(R.id.back_button).setOnClickListener(view -> finish());
    }

    private void createInvite() {
        setBusy(true);
        inviteRepository.createInvite().addOnCompleteListener(this, task -> {
            setBusy(false);
            if (!task.isSuccessful()) {
                statusText.setText(R.string.error_invite_create);
                return;
            }
            String code = task.getResult();
            codeText.setText(code);
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.invite_clip_label), code));
            }
            statusText.setText(R.string.invite_created_hint);
        });
    }

    private void setBusy(boolean busy) {
        createButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }
}
