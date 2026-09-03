package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthResult;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.ui.elder.PetActivity;

/** メールアドレス／パスワードでのログインと新規登録。 */
public class LoginActivity extends AppCompatActivity {

    private EditText emailInput;
    private EditText passwordInput;
    private EditText confirmPasswordInput;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button signInButton;
    private Button registerButton;
    private AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authRepository = AuthRepository.create(this);
        if (authRepository == null) {
            showSetupRequired();
            return;
        }

        setContentView(R.layout.activity_login);
        emailInput = findViewById(R.id.email_input);
        passwordInput = findViewById(R.id.password_input);
        confirmPasswordInput = findViewById(R.id.confirm_password_input);
        statusText = findViewById(R.id.status_text);
        progressBar = findViewById(R.id.progress);
        signInButton = findViewById(R.id.sign_in_button);
        registerButton = findViewById(R.id.register_button);

        signInButton.setOnClickListener(view -> signIn());
        registerButton.setOnClickListener(view -> register());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (authRepository != null && authRepository.getCurrentUser() != null) {
            openPetScreen();
        }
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
            statusText.setText(R.string.error_email_required);
            return false;
        }
        if (password.length() < 6) {
            statusText.setText(R.string.error_password_short);
            return false;
        }
        if (confirmPassword != null && !password.equals(confirmPassword)) {
            statusText.setText(R.string.error_password_mismatch);
            return false;
        }
        statusText.setText("");
        return true;
    }

    private void showError(Task<AuthResult> task) {
        Exception exception = task.getException();
        statusText.setText(exception == null
                ? R.string.error_auth_failed
                : AuthRepository.messageResFor(exception));
    }

    private void showSetupRequired() {
        setContentView(R.layout.activity_setup_required);
        findViewById(R.id.demo_button).setOnClickListener(view -> openPetScreen());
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
}
