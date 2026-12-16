package jp.ac.example.virtualpetwatch.ui.common;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 説明・同意画面に同意したかの端末内の記録。
 *
 * 説明文を大きく変えたときは {@link #CURRENT_VERSION} を上げると、次回起動で再び表示される。
 * 同意は端末（インストール）ごと。アカウントには紐づけない（個人を特定する情報を増やさない）。
 */
public final class ConsentStore {

    /** 説明文の版。文面を実質的に変えたら上げる */
    // 2: 保存期間の説明を実装に合わせ（集計は実験後に削除）、記録のきっかけを明記した
    // 3: おくすりの記録と、服薬管理の代わりではないことを追記した
    // 4: 選んだペットの種類と、ペットの成長の記録を追記した
    public static final int CURRENT_VERSION = 4;

    private static final String PREFS = "consent";
    private static final String KEY_VERSION = "accepted_version";

    private final SharedPreferences prefs;

    public ConsentStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isAccepted() {
        return prefs.getInt(KEY_VERSION, 0) >= CURRENT_VERSION;
    }

    public void accept() {
        prefs.edit().putInt(KEY_VERSION, CURRENT_VERSION).apply();
    }
}
