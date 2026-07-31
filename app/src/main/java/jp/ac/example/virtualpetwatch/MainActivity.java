package jp.ac.example.virtualpetwatch;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class MainActivity extends Activity {

    private int careCount = 0;
    private TextView statusText;
    private TextView petText;
    private TextView timelineText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(20));
        root.setBackgroundColor(Color.rgb(245, 248, 250));

        TextView title = new TextView(this);
        title.setText("仮想ペット見守り");
        title.setTextSize(28f);
        title.setTextColor(Color.rgb(24, 55, 91));
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("今日のペットのお世話");
        subtitle.setTextSize(16f);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(8), 0, dp(16));
        root.addView(subtitle, matchWrap());

        petText = new TextView(this);
        petText.setText("🐶\n\n元気に待ってるよ");
        petText.setTextSize(30f);
        petText.setGravity(Gravity.CENTER);
        petText.setTextColor(Color.rgb(24, 55, 91));
        petText.setBackgroundColor(Color.rgb(224, 239, 239));
        root.addView(petText, new LinearLayout.LayoutParams(-1, dp(230)));

        statusText = new TextView(this);
        statusText.setText("今日のお世話: 0件");
        statusText.setTextSize(18f);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, dp(16), 0, dp(12));
        root.addView(statusText, matchWrap());

        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonRow.setGravity(Gravity.CENTER);
        String[] labels = {"起床", "ごはん", "おさんぽ", "おやすみ"};
        for (String label : labels) {
            Button button = new Button(this);
            button.setText(label);
            button.setTextSize(13f);
            button.setOnClickListener(view -> recordCare(label));

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(58), 1f);
            params.setMargins(dp(3), 0, dp(3), 0);
            buttonRow.addView(button, params);
        }
        root.addView(buttonRow, matchWrap());

        timelineText = new TextView(this);
        timelineText.setText("\n今日の記録");
        timelineText.setTextSize(15f);
        timelineText.setTextColor(Color.DKGRAY);
        timelineText.setPadding(dp(8), dp(12), dp(8), 0);
        root.addView(timelineText, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
    }

    private void recordCare(String label) {
        careCount += 1;
        statusText.setText("今日のお世話: " + careCount + "件");
        petText.setText("🐶\n\n「" + label + "」ありがとう！");

        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        timelineText.append("\n" + time + "  " + label + "  ○");
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
