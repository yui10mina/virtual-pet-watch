package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;

/**
 * 起動エントリ。読み込み中表示を出し、{@link AppRouter} で振り分ける。
 * 役割の取得に失敗したら、その場で再試行できるようにする。
 * 説明・同意（{@link ConsentStore}）が済んでいなければ、ログインより先に {@link ConsentActivity} を出す。
 */
public class MainActivity extends AppCompatActivity {

    private View loadingGroup;
    private View errorGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!new ConsentStore(this).isAccepted()) {
            startActivity(new Intent(this, ConsentActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        loadingGroup = findViewById(R.id.loading_group);
        errorGroup = findViewById(R.id.error_group);
        findViewById(R.id.retry_button).setOnClickListener(view -> route());
        route();
    }

    private void route() {
        loadingGroup.setVisibility(View.VISIBLE);
        errorGroup.setVisibility(View.GONE);
        AppRouter.routeAndFinish(this, () -> {
            loadingGroup.setVisibility(View.GONE);
            errorGroup.setVisibility(View.VISIBLE);
        });
    }
}
