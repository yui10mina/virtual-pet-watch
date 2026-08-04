package jp.ac.example.virtualpetwatch;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.google.firebase.auth.AuthResult;

public class LoginActivity extends Activity {

    private EditText emailInput;
    private EditText passwordInput;
    private EditText confirmPasswordInput;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button signInButton;
    private Button registerButton;
    private FirebaseAuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authRepository = FirebaseAuthRepository.create(this);
        if (authRepository == null) {
            showSetupMessage();
            return;
        }

        setContentView(createContentView());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (authRepository != null && authRepository.getCurrentUser() != null) {
            openPetScreen();
        }
    }

    private View createContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(28), dp(36), dp(28), dp(28));
        root.setBackgroundColor(Color.rgb(245, 248, 250));

        TextView title = new TextView(this);
        title.setText("仮想ペット見守り");
        title.setTextSize(28f);
        title.setTextColor(Color.rgb(24, 55, 91));
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView description = new TextView(this);
        description.setText("家族グループに参加するためにログインしてください");
        description.setTextSize(16f);
        description.setGravity(Gravity.CENTER);
        description.setPadding(0, dp(12), 0, dp(24));
        root.addView(description, matchWrap());

        emailInput = new EditText(this);
        emailInput.setHint("メールアドレス");
        emailInput.setSingleLine(true);
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        root.addView(emailInput, matchWrap());

        passwordInput = new EditText(this);
        passwordInput.setHint("パスワード（6文字以上）");
        passwordInput.setSingleLine(true);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams passwordParams = matchWrap();
        passwordParams.topMargin = dp(12);
        root.addView(passwordInput, passwordParams);

        confirmPasswordInput = new EditText(this);
        confirmPasswordInput.setHint("パスワード（確認）");
        confirmPasswordInput.setSingleLine(true);
        confirmPasswordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams confirmParams = matchWrap();
        confirmParams.topMargin = dp(12);
        root.addView(confirmPasswordInput, confirmParams);

        signInButton = new Button(this);
        signInButton.setText("ログイン");
        signInButton.setOnClickListener(view -> signIn());
        LinearLayout.LayoutParams signInParams = matchWrap();
        signInParams.topMargin = dp(20);
        root.addView(signInButton, signInParams);

        registerButton = new Button(this);
        registerButton.setText("新しく登録する");
        registerButton.setOnClickListener(view -> register());
        root.addView(registerButton, matchWrap());

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        progressParams.topMargin = dp(12);
        root.addView(progressBar, progressParams);

        statusText = new TextView(this);
        statusText.setTextSize(15f);
        statusText.setTextColor(Color.DKGRAY);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(12), 0, 0);
        root.addView(statusText, matchWrap());

        return root;
    }

    private void signIn() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        if (!validate(email, password, null)) {
            return;
        }

        setBusy(true);
        authRepository.signIn(email, password).addOnCompleteListener(this, task -> {
            setBusy(false);
            if (task.isSuccessful()) {
                openPetScreen();
            } else {
                showError(task);
            }
        });
    }

    private void register() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        String confirmPassword = confirmPasswordInput.getText().toString();
        if (!validate(email, password, confirmPassword)) {
            return;
        }

        setBusy(true);
        authRepository.register(email, password).addOnCompleteListener(this, task -> {
            setBusy(false);
            if (task.isSuccessful()) {
                openPetScreen();
            } else {
                showError(task);
            }
        });
    }

    private boolean validate(String email, String password, String confirmPassword) {
        if (email.isEmpty()) {
            statusText.setText("メールアドレスを入力してください。");
            return false;
        }
        if (password.length() < 6) {
            statusText.setText("パスワードは6文字以上で入力してください。");
            return false;
        }
        if (confirmPassword != null && !password.equals(confirmPassword)) {
            statusText.setText("パスワードが一致していません。");
            return false;
        }
        statusText.setText("");
        return true;
    }

    private void showError(com.google.android.gms.tasks.Task<AuthResult> task) {
        Exception exception = task.getException();
        statusText.setText(exception == null
                ? "認証に失敗しました。"
                : FirebaseAuthRepository.messageFor(exception));
    }

    private void showSetupMessage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(28), dp(28), dp(28));

        TextView title = new TextView(this);
        title.setText("Firebaseの設定が必要です");
        title.setTextSize(24f);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView message = new TextView(this);
        message.setText("Firebase Consoleでアプリを登録し、app/google-services.jsonを配置してください。");
        message.setTextSize(16f);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(16), 0, dp(16));
        root.addView(message, matchWrap());

        Button demoButton = new Button(this);
        demoButton.setText("設定前のデモ画面を開く");
        demoButton.setOnClickListener(view -> openPetScreen());
        root.addView(demoButton, matchWrap());

        setContentView(root);
    }

    private void setBusy(boolean busy) {
        signInButton.setEnabled(!busy);
        registerButton.setEnabled(!busy);
        progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void openPetScreen() {
        startActivity(new Intent(this, PetActivity.class));
        finish();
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
