package jp.ac.example.virtualpetwatch.ui.common;

import android.app.Activity;
import android.content.Intent;

import jp.ac.example.virtualpetwatch.data.AuthRepository;
import jp.ac.example.virtualpetwatch.data.GroupRepository;
import jp.ac.example.virtualpetwatch.ui.elder.PetActivity;
import jp.ac.example.virtualpetwatch.ui.family.FamilyHomeActivity;

/**
 * ログイン状態と役割から最初の画面を決める。
 *
 * <pre>
 *   Firebase 未設定            → PetActivity（デモモード）
 *   未ログイン                → LoginActivity
 *   users/{uid} なし          → RoleSelectActivity
 *   role == elder             → PetActivity
 *   role == family            → FamilyHomeActivity
 *   users/{uid} の取得に失敗   → onLoadFailed（再試行を促す。役割選択には流さない）
 * </pre>
 *
 * users/{uid} は端末の控えを先に見る。控えに役割があればサーバーを待たずに開く。
 *
 * 「未登録」と「取得できなかった」は区別する。取得失敗を未登録扱いにすると、
 * 通信が不安定なだけの既存ユーザーが役割選択に戻されてしまう。
 */
public final class AppRouter {

    private AppRouter() {
    }

    /** 振り分け先を開き、呼び出し元の Activity を閉じる。取得失敗時は MainActivity の再試行画面へ。 */
    public static void routeAndFinish(Activity from) {
        routeAndFinish(from, () -> open(from, MainActivity.class));
    }

    /**
     * @param onLoadFailed users/{uid} を読めなかったときの処理（画面側で再試行を出す）
     */
    public static void routeAndFinish(Activity from, Runnable onLoadFailed) {
        if (!AuthRepository.isConfigured(from)) {
            open(from, PetActivity.class);
            return;
        }

        GroupRepository groups = GroupRepository.create(from);
        if (groups == null) {
            open(from, LoginActivity.class);
            return;
        }

        // 起動のたびにサーバーの返事を待たない（通信が遅い場所で画面が出ないのを防ぐ）
        groups.loadMembershipCacheFirst().addOnCompleteListener(from, task -> {
            if (from.isFinishing() || from.isDestroyed()) {
                return;
            }
            if (!task.isSuccessful()) {
                onLoadFailed.run();
                return;
            }
            GroupRepository.Membership membership = task.getResult();
            if (membership == null) {
                open(from, RoleSelectActivity.class);
            } else if (membership.isFamily()) {
                open(from, FamilyHomeActivity.class);
            } else {
                open(from, PetActivity.class);
            }
        });
    }

    /** 役割が確定している遷移。新しいタスクとして開き、戻るで前の画面に戻らないようにする。 */
    public static void open(Activity from, Class<?> target) {
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }
}
