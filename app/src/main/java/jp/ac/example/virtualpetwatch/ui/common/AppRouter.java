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
 * </pre>
 */
public final class AppRouter {

    private AppRouter() {
    }

    /** 振り分け先を開き、呼び出し元の Activity を閉じる。 */
    public static void routeAndFinish(Activity from) {
        if (!AuthRepository.isConfigured(from)) {
            open(from, PetActivity.class);
            return;
        }

        GroupRepository groups = GroupRepository.create(from);
        if (groups == null) {
            open(from, LoginActivity.class);
            return;
        }

        groups.loadMembership().addOnCompleteListener(from, task -> {
            if (from.isFinishing() || from.isDestroyed()) {
                return;
            }
            GroupRepository.Membership membership = task.isSuccessful() ? task.getResult() : null;
            if (membership == null) {
                // 未登録、または取得失敗。役割選択は冪等（既存の役割は上書きされない）なのでここへ寄せる。
                open(from, RoleSelectActivity.class);
            } else if (membership.isFamily()) {
                open(from, FamilyHomeActivity.class);
            } else {
                open(from, PetActivity.class);
            }
        });
    }

    private static void open(Activity from, Class<?> target) {
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }
}
