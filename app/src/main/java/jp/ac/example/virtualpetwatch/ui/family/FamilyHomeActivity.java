package jp.ac.example.virtualpetwatch.ui.family;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseUser;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.ui.common.AppRouter;

/**
 * 家族モードのホーム。B-01 で当日のタイムライン（dailySummaries の購読）をここに載せる。
 * 今は参加状態とログアウトだけ。
 */
public class FamilyHomeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_family_home);

        AuthRepository auth = AuthRepository.create(this);
        TextView accountStatus = findViewById(R.id.account_status);
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        accountStatus.setText(user == null
                ? getString(R.string.status_not_logged_in)
                : getString(R.string.status_logged_in, user.getEmail()));

        findViewById(R.id.logout_button).setOnClickListener(view -> {
            if (auth != null) {
                auth.signOut();
            }
            AppRouter.routeAndFinish(this);
        });
    }
}
