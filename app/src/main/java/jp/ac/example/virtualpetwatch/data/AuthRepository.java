package jp.ac.example.virtualpetwatch.data;

import android.content.Context;

import androidx.annotation.StringRes;

import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;

import jp.ac.example.virtualpetwatch.R;

/**
 * Firebase Authentication の薄いラッパー。
 *
 * google-services.json が無い環境では {@link #create(Context)} が null を返し、
 * 呼び出し側はデモモードとして動作する。
 */
public final class AuthRepository {

    private final FirebaseAuth auth;

    private AuthRepository(FirebaseAuth auth) {
        this.auth = auth;
    }

    public static AuthRepository create(Context context) {
        if (!isConfigured(context)) {
            return null;
        }
        return new AuthRepository(FirebaseAuth.getInstance());
    }

    /** Firebase の設定ファイルが組み込まれているか。 */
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

    /** 認証エラーを利用者向けの文言リソースに変換する。 */
    @StringRes
    public static int messageResFor(Exception exception) {
        if (exception instanceof FirebaseAuthException) {
            String errorCode = ((FirebaseAuthException) exception).getErrorCode();
            switch (errorCode) {
                case "ERROR_INVALID_EMAIL":
                    return R.string.error_auth_invalid_email;
                case "ERROR_USER_NOT_FOUND":
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_INVALID_LOGIN_CREDENTIALS":
                    return R.string.error_auth_wrong_credentials;
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return R.string.error_auth_email_in_use;
                case "ERROR_WEAK_PASSWORD":
                    return R.string.error_auth_weak_password;
                case "ERROR_NETWORK_REQUEST_FAILED":
                    return R.string.error_auth_network;
                default:
                    return R.string.error_auth_generic;
            }
        }
        return R.string.error_auth_generic;
    }
}
