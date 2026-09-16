package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import jp.ac.example.virtualpetwatch.R;

/**
 * 初回起動の説明・同意画面（E-04）。
 *
 * 伝えること: このアプリは見守りサービス・緊急通報・健康状態の判定の代わりではないこと、
 * 記録される内容と記録されない内容、誰が見られるか、保存期間と削除の方法、参加はいつでも
 * やめられること。文字は大きく、操作は「同意して始める」の 1 つに絞る。
 *
 * 同意しない場合はアプリを閉じる（ログインや記録には進まない）。
 */
public class ConsentActivity extends AppCompatActivity {

    /** 既に同意済みでも説明を読み直すために開くとき true */
    public static final String EXTRA_READ_ONLY = "read_only";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_consent);

        ConsentStore store = new ConsentStore(this);
        boolean readOnly = getIntent().getBooleanExtra(EXTRA_READ_ONLY, false);

        if (readOnly) {
            findViewById(R.id.accept_button).setVisibility(android.view.View.GONE);
            findViewById(R.id.decline_button).setVisibility(android.view.View.GONE);
            findViewById(R.id.close_button).setVisibility(android.view.View.VISIBLE);
            findViewById(R.id.close_button).setOnClickListener(view -> finish());
            return;
        }

        findViewById(R.id.accept_button).setOnClickListener(view -> {
            store.accept();
            Intent intent = new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
        findViewById(R.id.decline_button).setOnClickListener(view -> finishAffinity());
    }
}
