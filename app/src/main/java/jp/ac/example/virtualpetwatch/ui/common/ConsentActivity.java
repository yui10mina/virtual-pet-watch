package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.pm.PackageInfoCompat;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.ui.elder.InviteActivity;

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
    /** 本人画面から開いたとき true。「家族を招待」「ログアウト」を一番下に出す */
    public static final String EXTRA_ELDER_TOOLS = "elder_tools";
    /** 家族ホームから開いたとき true。「ログアウト」だけを一番下に出す */
    public static final String EXTRA_FAMILY_TOOLS = "family_tools";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_consent);

        showVersion();
        ConsentStore store = new ConsentStore(this);
        boolean readOnly = getIntent().getBooleanExtra(EXTRA_READ_ONLY, false);

        if (readOnly) {
            findViewById(R.id.accept_button).setVisibility(View.GONE);
            findViewById(R.id.decline_button).setVisibility(View.GONE);
            findViewById(R.id.close_button).setVisibility(View.VISIBLE);
            findViewById(R.id.close_button).setOnClickListener(view -> finish());
            if (getIntent().getBooleanExtra(EXTRA_ELDER_TOOLS, false)) {
                showTools(true);
            } else if (getIntent().getBooleanExtra(EXTRA_FAMILY_TOOLS, false)) {
                showTools(false);
            }
            return;
        }

        findViewById(R.id.accept_button).setOnClickListener(view -> {
            store.accept();
            Intent intent = new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
        // 押すと即終了する操作なので、誤タップに備えて一度だけ確認する（requirements.md §4）
        findViewById(R.id.decline_button).setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.consent_decline_confirm_title)
                .setMessage(R.string.consent_decline_confirm_message)
                .setPositiveButton(R.string.consent_decline_confirm_ok, (d, w) -> finishAffinity())
                .setNegativeButton(R.string.consent_decline_confirm_cancel, null)
                .show());
    }

    /** ヘッダーから外した「家族を招待」（本人だけ）と「ログアウト」。セットアップ時に班員が使う */
    private void showTools(boolean elder) {
        findViewById(R.id.elder_tools).setVisibility(View.VISIBLE);
        findViewById(R.id.invite_button).setVisibility(elder ? View.VISIBLE : View.GONE);
        findViewById(R.id.invite_button).setOnClickListener(view ->
                startActivity(new Intent(this, InviteActivity.class)));
        // 誤タップでログアウトすると本人にはやり直しが難しいので、一度だけ確認する
        findViewById(R.id.logout_button).setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.logout_confirm_title)
                .setMessage(R.string.logout_confirm_message)
                .setPositiveButton(R.string.action_logout, (d, w) -> {
                    AuthRepository auth = AuthRepository.create(this);
                    if (auth != null) {
                        auth.signOut();
                    }
                    AppRouter.routeAndFinish(this);
                })
                .setNegativeButton(R.string.consent_decline_confirm_cancel, null)
                .show());
    }

    /** 一番下に版を出す。問い合わせや不具合報告で「どの版か」を聞けるようにする */
    private void showVersion() {
        TextView version = findViewById(R.id.version_text);
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version.setText(getString(R.string.app_version_format,
                    info.versionName, PackageInfoCompat.getLongVersionCode(info)));
        } catch (PackageManager.NameNotFoundException e) {
            version.setVisibility(View.GONE);
        }
    }
}
