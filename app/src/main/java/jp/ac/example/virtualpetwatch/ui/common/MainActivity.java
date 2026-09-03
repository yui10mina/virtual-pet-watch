package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.ui.elder.PetActivity;

/**
 * 起動時の振り分け。
 *
 * Firebase 未設定 → デモモードのペット画面、未ログイン → ログイン画面、
 * ログイン済み → ペット画面。役割（本人／家族）による分岐は A-02 で追加する。
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AuthRepository.isConfigured(this)) {
            open(PetActivity.class);
            return;
        }

        AuthRepository authRepository = AuthRepository.create(this);
        if (authRepository != null && authRepository.getCurrentUser() != null) {
            open(PetActivity.class);
        } else {
            open(LoginActivity.class);
        }
    }

    private void open(Class<?> activity) {
        startActivity(new Intent(this, activity));
        finish();
    }
}
