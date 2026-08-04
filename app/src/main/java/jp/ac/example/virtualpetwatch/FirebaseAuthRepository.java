package jp.ac.example.virtualpetwatch;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;

/**
 * Small Java wrapper around Firebase Authentication.
 *
 * Keeping Firebase calls here makes the Activity responsible for the screen
 * state only. A Firebase project-specific google-services.json is required
 * for real authentication; the app can still run in local demo mode without it.
 */
public final class FirebaseAuthRepository {

    private final FirebaseAuth auth;

    private FirebaseAuthRepository(FirebaseAuth auth) {
        this.auth = auth;
    }

    public static FirebaseAuthRepository create(Context context) {
        if (!isConfigured(context)) {
            return null;
        }
        return new FirebaseAuthRepository(FirebaseAuth.getInstance());
    }

    public static boolean isConfigured(Context context) {
        Context applicationContext = context.getApplicationContext();
        return !FirebaseApp.getApps(applicationContext).isEmpty();
    }

    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    public Task<AuthResult> signIn(String email, String password) {
        return auth.signInWithEmailAndPassword(email, password);
    }

    public Task<AuthResult> register(String email, String password) {
        return auth.createUserWithEmailAndPassword(email, password);
    }

    public void signOut() {
        auth.signOut();
    }

    @NonNull
    public static String messageFor(Exception exception) {
        if (exception instanceof FirebaseAuthException) {
            String errorCode = ((FirebaseAuthException) exception).getErrorCode();
            switch (errorCode) {
                case "ERROR_INVALID_EMAIL":
                    return "メールアドレスの形式を確認してください。";
                case "ERROR_USER_NOT_FOUND":
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_INVALID_LOGIN_CREDENTIALS":
                    return "メールアドレスまたはパスワードが正しくありません。";
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return "このメールアドレスはすでに登録されています。";
                case "ERROR_WEAK_PASSWORD":
                    return "パスワードは6文字以上で入力してください。";
                case "ERROR_NETWORK_REQUEST_FAILED":
                    return "通信できません。ネットワークを確認してください。";
                default:
                    return "認証に失敗しました。もう一度お試しください。";
            }
        }
        return "認証に失敗しました。もう一度お試しください。";
    }
}
