package jp.ac.example.virtualpetwatch.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import jp.ac.example.virtualpetwatch.ui.elder.PetActivity;

/**
 * デバッグビルド限定。ペットの成長を短い時間で見せる・確かめる（発表のデモ用）。アプリを開いた状態で送る。
 *
 * <pre>
 * # 3 点で育つようにする（0 でふつうの 60 点に戻す。アプリを閉じても残る）
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPetReceiver --ei grow_at 3
 * # 点数を差し替えて見た目だけ確かめる（サーバーの値は変わらない）
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPetReceiver --ei points 50
 * # 育つ前に戻す（部屋の小物も片づける）。choose を付けると、選ぶところからやり直す（サーバーに選んだ子が残っていれば、その子に戻る）
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPetReceiver --ez reset true --ez choose true
 * # 卵から見せる（今日の記録と点数が残っていると、すぐ生まれた姿になる）
 * adb shell am broadcast -n jp.ac.example.virtualpetwatch/.notify.DebugPetReceiver --ez reset true --ez egg true
 * </pre>
 */
public class DebugPetReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // キーは ui.elder.PetStore と同じ
        SharedPreferences prefs = context.getSharedPreferences("pet", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (intent.hasExtra("grow_at")) {
            int points = intent.getIntExtra("grow_at", 0);
            if (points > 0) {
                editor.putInt("debug_grow_points", points);
            } else {
                editor.remove("debug_grow_points");
            }
        }
        if (intent.getBooleanExtra("reset", false)) {
            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith("grown_") || key.startsWith("items_") || (key.startsWith("species_") && intent.getBooleanExtra("choose", false))) {
                    editor.remove(key);
                }
            }
        }
        if (intent.getBooleanExtra("egg", false)) {
            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith("species_")) {
                    editor.putBoolean("egg_" + key.substring("species_".length()), true);
                }
            }
        }
        editor.commit();

        // 画面を作り直して、いまの設定で表示する
        Intent open = new Intent(context, PetActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        if (intent.hasExtra("points")) {
            open.putExtra(PetActivity.EXTRA_DEBUG_POINTS, intent.getIntExtra("points", 0));
        }
        context.startActivity(open);
    }
}
