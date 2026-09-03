package jp.ac.example.virtualpetwatch.ui.common;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;

/**
 * 起動エントリ。読み込み中表示を出し、{@link AppRouter} で振り分ける。
 * 役割の取得に失敗したら、その場で再試行できるようにする。
 */
public class MainActivity extends AppCompatActivity {

    private View loadingGroup;
    private View errorGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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
