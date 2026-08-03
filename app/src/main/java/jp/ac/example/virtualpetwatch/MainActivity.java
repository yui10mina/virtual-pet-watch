package jp.ac.example.virtualpetwatch;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!FirebaseAuthRepository.isConfigured(this)) {
            openPetScreen();
            return;
        }

        FirebaseAuthRepository authRepository = FirebaseAuthRepository.create(this);
        if (authRepository != null && authRepository.getCurrentUser() != null) {
            openPetScreen();
        } else {
            openLoginScreen();
        }
    }

    private void openLoginScreen() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private void openPetScreen() {
        startActivity(new Intent(this, PetActivity.class));
        finish();
    }
}
