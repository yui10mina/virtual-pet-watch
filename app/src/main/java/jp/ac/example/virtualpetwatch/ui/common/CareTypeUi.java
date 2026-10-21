package jp.ac.example.virtualpetwatch.ui.common;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.domain.CareType;

/** 行動の種別ごとの線アイコンと色。本人画面と家族画面で共通（docs/ui-proposal §2）。 */
public final class CareTypeUi {

    private CareTypeUi() {
    }

    public static @DrawableRes int iconFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.drawable.ic_sun;
            case MEAL:
                return R.drawable.ic_bowl;
            case WALK:
                return R.drawable.ic_paw;
            case MEDICINE:
                return R.drawable.ic_pill;
            case SLEEP:
            default:
                return R.drawable.ic_moon;
        }
    }

    /** アイコンの丸の地色（壁色を流用） */
    public static @ColorRes int tintFor(CareType type) {
        switch (type) {
            case WAKE:
                return R.color.tint_wake;
            case MEAL:
                return R.color.tint_meal;
            case WALK:
                return R.color.tint_walk;
            case MEDICINE:
                return R.color.tint_medicine;
            case SLEEP:
            default:
                return R.color.tint_sleep;
        }
    }

    /** "H:mm" を 0 時からの分にする。読めなければ末尾に並ぶよう最大値 */
    public static int minutesOf(String hhmm) {
        if (hhmm == null) {
            return Integer.MAX_VALUE;
        }
        String[] parts = hhmm.split(":");
        if (parts.length != 2) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }
}
