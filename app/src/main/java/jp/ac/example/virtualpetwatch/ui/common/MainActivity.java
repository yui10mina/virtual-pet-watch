package jp.ac.example.virtualpetwatch.ui.common;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;

/** 起動エントリ。読み込み中表示を出し、{@link AppRouter} で振り分ける。 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        AppRouter.routeAndFinish(this);
    }
}
