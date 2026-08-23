package jp.ac.example.virtualpetwatch;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public class FamilyInviteActivity extends Activity {

    private EditText codeInput;
    private EditText displayNameInput;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button createInviteButton;
    private Button claimInviteButton;
    private FamilyInviteRepository inviteRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        inviteRepository = FamilyInviteRepository.create(this);
        if (inviteRepository == null) {
            showSetupMessage();
            return;
        }
        setContentView(createContentView());
    }

    private LinearLayout createContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(28), dp(28), dp(28));
        root.setBackgroundColor(Color.rgb(245, 248, 250));

        TextView title = new TextView(this);
        title.setText("家族グループ");
        title.setTextSize(26f);
        title.setTextColor(Color.rgb(24, 55, 91));
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView description = new TextView(this);
        description.setText("高齢者側は招待コードを発行し、家族側はコードを入力して参加します。招待コードの有効期限は7日間です。");
        description.setTextSize(15f);
        description.setTextColor(Color.DKGRAY);
        description.setPadding(0, dp(16), 0, dp(20));
        root.addView(description, matchWrap());

        createInviteButton = new Button(this);
        createInviteButton.setText("家族招待コードを発行");
        createInviteButton.setOnClickListener(view -> createInvite());
        root.addView(createInviteButton, matchWrap());

        codeInput = new EditText(this);
        codeInput.setHint("招待コード（8文字）");
        codeInput.setSingleLine(true);
        codeInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        LinearLayout.LayoutParams codeParams = matchWrap();
        codeParams.topMargin = dp(24);
        root.addView(codeInput, codeParams);

        displayNameInput = new EditText(this);
        displayNameInput.setHint("表示名（任意）");
        displayNameInput.setSingleLine(true);
        LinearLayout.LayoutParams nameParams = matchWrap();
        nameParams.topMargin = dp(12);
        root.addView(displayNameInput, nameParams);

        claimInviteButton = new Button(this);
        claimInviteButton.setText("家族グループに参加");
        claimInviteButton.setOnClickListener(view -> claimInvite());
        LinearLayout.LayoutParams claimParams = matchWrap();
        claimParams.topMargin = dp(12);
        root.addView(claimInviteButton, claimParams);

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(ProgressBar.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressParams.topMargin = dp(12);
        root.addView(progressBar, progressParams);

        statusText = new TextView(this);
        statusText.setTextSize(15f);
        statusText.setTextColor(Color.DKGRAY);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(16), 0, 0);
        root.addView(statusText, matchWrap());

        return root;
    }

    private void createInvite() {
        setBusy(true);
        inviteRepository.createInvite().addOnCompleteListener(this, task -> {
            setBusy(false);
            if (!task.isSuccessful()) {
                showTaskError(task.getException(), "招待コードを発行できませんでした。");
                return;
            }

            String code = task.getResult();
            codeInput.setText(code);
            ClipboardManager clipboard = (ClipboardManager) getSystemService(
                    Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("招待コード", code));
            }
            statusText.setText("招待コード「" + code + "」を発行しました。クリップボードにもコピーしました。");
        });
    }

    private void claimInvite() {
        String code = codeInput.getText().toString();
        if (code.replace("-", "").trim().length() != 8) {
            statusText.setText("招待コードは8文字で入力してください。");
            return;
        }

        setBusy(true);
        inviteRepository.claimInvite(
                code,
                displayNameInput.getText().toString()
        ).addOnCompleteListener(this, task -> {
            setBusy(false);
            if (!task.isSuccessful()) {
                showTaskError(task.getException(), "家族グループへの参加に失敗しました。");
                return;
            }

            statusText.setText("家族グループに参加しました。タイムラインは次の実装で追加します。");
            setResult(RESULT_OK);
        });
    }

    private void showTaskError(Exception exception, String fallback) {
        if (exception instanceof IllegalArgumentException) {
            statusText.setText(exception.getMessage());
            return;
        }
        statusText.setText(fallback);
    }

    private void setBusy(boolean busy) {
        createInviteButton.setEnabled(!busy);
        claimInviteButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? ProgressBar.VISIBLE : ProgressBar.GONE);
    }

    private void showSetupMessage() {
        TextView message = new TextView(this);
        message.setText("Firebaseの設定とログインが必要です。");
        message.setTextSize(18f);
        message.setGravity(Gravity.CENTER);
        setContentView(message);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
